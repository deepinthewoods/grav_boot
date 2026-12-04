package com.niz.world.map;

import com.niz.game.system.OnMapSystem;
import com.niz.game.system.WorkerSystem;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.niz.game.FrameSystem;
import com.niz.game.GameEngine;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.pathfinding.AStar;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.IntArray;
import com.badlogic.gdx.utils.LongArray;
import com.badlogic.gdx.utils.LongMap;
import com.badlogic.gdx.utils.ObjectMap;
import com.badlogic.gdx.utils.Pools;
import com.niz.world.blocks.Blocks;
import com.niz.game.entity.EntityFactory;
import com.niz.util.SimplexNoise;
import com.niz.world.WorldDefinition;
import com.niz.world.WorldJob;
import com.niz.world.mapgen.DungeonLevelJob;
import com.niz.world.mapgen.SurfaceChunkJob;
import com.niz.world.mapgen.SurfaceGenerator;
import com.niz.world.persistence.ChunkIO;
import com.niz.world.persistence.LoadChunkJob;
import com.niz.world.persistence.SaveChunkJob;
import com.niz.game.component.Buckets;
import com.niz.game.component.CameraControl;
import com.niz.game.component.DragController;
import com.niz.game.component.PlaceAtStartPoint;
import com.niz.game.component.Player;
import com.niz.game.component.Position;
import com.niz.game.component.WeaponSensor;
import com.badlogic.gdx.Gdx;
import java.io.IOException;

/**
 * Owns the active {@link Space} and streams its chunks in and out around the players. Chunks are keyed by
 * {@link #chunkKey(int, int)} and tracked in a {@link ChunkState} map. World coordinates are non-negative.
 */
public class OverworldSystem extends FrameSystem {
	/** Chunks loaded around a focus point: +-2 horizontally, +-1 vertically. */
	public static final int LOAD_RADIUS_X = 2, LOAD_RADIUS_Y = 1;
	/** Chunks stay loaded one chunk further out than they are loaded in (hysteresis). */
	public static final int UNLOAD_RADIUS_X = LOAD_RADIUS_X + 1, UNLOAD_RADIUS_Y = LOAD_RADIUS_Y + 1;

	private static final String TAG = "Overworld syatem";

	private static final int NEW_GAME_MAP_WIDTH = 256;

	private static final int NEW_GAME_HEIGHT = 256;

	/** The dungeon the room editor opens (a new game starts on the surface). */
	public static final int NEW_GAME_DUNGEON_ID = 0;
	/**
	 * Arrivals next to a door are placed this many tiles away from it, so that arriving does not put the traveller in
	 * contact with a door (which would use it again at once).
	 */
	public static final float DOOR_ARRIVAL_OFFSET = 2f;

	/**
	 * Chunk states per space, keyed by {@code Space.toString()}. A save job can outlive the space it belongs to, and its
	 * entry must not be confused with the same chunk key of the space the player is in by then.
	 */
	private final ObjectMap<String, LongMap<ChunkState>> statesBySpace = new ObjectMap<String, LongMap<ChunkState>>();
	/** States of the active space: a view into {@link #statesBySpace}. */
	private LongMap<ChunkState> states;
	/** Chunks that are LOADED (attached to the engine), by key. Always chunks of the active space. */
	private final LongMap<Map> maps = new LongMap<Map>();
	/** Open tickets of the active space, by chunk key: chunks being built whose entities are not in the engine yet. */
	private final LongMap<ChunkTicket> tickets = new LongMap<ChunkTicket>();
	private Space space = Space.menu();
	private SurfaceGenerator surfaceGenerator;

	/** Where TO_SURFACE puts the traveller: the surface door the player last used, or the spawn point before any. */
	private float surfaceReturnX, surfaceReturnY;
	private boolean hasSurfaceReturn;

	/** A chunk whose job failed is asked for again only after this many updates, so a permanent fault does not spin. */
	private static final int RETRY_AFTER_FRAMES = 120;
	/** Update counter, for {@link #retryAtFrame}. */
	private int frame;
	/** Chunks of the active space whose job failed, by key: the update at which they may be requested again. */
	private final LongMap<Integer> retryAtFrame = new LongMap<Integer>();

	/** The player's chunk and its neighbours (this many chunks each way) must be ready before the simulation runs. */
	public static final int REQUIRED_RADIUS = 1;
	/** Save jobs queued and not yet committed, to hurry one up when the player turns back to its chunk. */
	private final Array<SaveChunkJob> saveJobs = new Array<SaveChunkJob>();
	/** The game engine, when this world runs in one: the stall flag and event live there. Null in a bare engine. */
	private GameEngine gameEngine;
	private boolean stalled;

	private final IntArray focusChunks = new IntArray();
	private final LongArray tmpKeys = new LongArray();
	private final Vector2 focusTmp = new Vector2();

	private ImmutableArray<Entity> entities;
	static ComponentMapper<Player>playerM = ComponentMapper.getFor(Player.class);

	public static long chunkKey(int cx, int cy) {
		return ((long) cx << 32) | (cy & 0xffffffffL);
	}

	public static int keyChunkX(long key) {
		return (int) (key >> 32);
	}

	public static int keyChunkY(long key) {
		return (int) key;
	}

	public Map obtainChunk() {
        Map map = engine.createComponent(Map.class).size(space.chunkWidth, space.chunkHeight);
        // World chunks need their graph rebuilt. The selection map is used to measure jumps first.
        for (int i = 0; i < map.width * map.height; i++) map.dirtyPath.set(i);
        map.free = false;
        return map;
    }

	private MapSystem mapSystem;

	private ComponentMapper<Position> posM;

	private ComponentMapper<PlaceAtStartPoint> placeM;

	private EngineNiz engine;

	/** Dungeon level of the active space (0 elsewhere). Used by the parallax and for naming saved files. */
	public int currentZ = 0;

	private WorkerSystem workSys;

	private ImmutableArray<Entity> positionEntities;


	private ImmutableArray<Entity> playerEntities;

	public Space space() {
		return space;
	}

	private LongMap<ChunkState> statesFor(Space forSpace) {
		String id = forSpace.toString();
		LongMap<ChunkState> map = statesBySpace.get(id);
		if (map == null) {
			map = new LongMap<ChunkState>();
			statesBySpace.put(id, map);
		}
		return map;
	}

	/** Forgets the state table of a space that is no longer active once it has nothing in it. */
	private void forgetIfIdle(Space forSpace, LongMap<ChunkState> table) {
		if (table.size == 0 && table != states) statesBySpace.remove(forSpace.toString());
	}

	private void setSpace(Space newSpace) {
		space = newSpace;
		states = statesFor(newSpace);
		currentZ = newSpace.kind == Space.Kind.DUNGEON ? newSpace.level : 0;
		retryAtFrame.clear();
	}

	/**
	 * The chunk containing a world tile, or null when it is out of bounds or not loaded. The active space's chunk
	 * grid decides which chunk that is.
	 */
	public Map getMapFor(int x, int y) {
		if (x < 0 || y < 0) return null;
		int cx = x / space.chunkWidth, cy = y / space.chunkHeight;
		if (cx >= space.chunksX || cy >= space.chunksY) return null;
		return maps.get(chunkKey(cx, cy));
	}

	/** Block at a world tile, or the space's outside block when no chunk is loaded there. */
	public int getBlock(int x, int y) {
		Map map = getMapFor(x, y);
		if (map == null) return space.outsideBlock;
		int lx = x - (int) map.offset.x, ly = y - (int) map.offset.y;
		if (lx < 0 || ly < 0 || lx >= map.width || ly >= map.height) return space.outsideBlock;
		return map.tiles[ly + lx * map.width];
	}

	@Override
	public void addedToEngine(Engine engine) {
		Family entityFamily = Family.all(Position.class, Player.class).get();

		entities = engine.getEntitiesFor(entityFamily);
		posM = ComponentMapper.getFor(Position.class);
		placeM = ComponentMapper.getFor(PlaceAtStartPoint.class);

		engine.getSystem(OnMapSystem.class).overworld = this;

		playerEntities = engine.getEntitiesFor(Family.all(Player.class).get());

		mapSystem = engine.getSystem(MapSystem.class);
		mapSystem.overworld = this;
		this.engine = (EngineNiz) engine;
		gameEngine = engine instanceof GameEngine ? (GameEngine) engine : null;
		workSys = engine.getSystem(WorkerSystem.class);
		// Saved with a chunk: everything with a position except players, the camera, weapon sensors and the drag
		// controller. Sensors follow their owner every frame and belong to its inventory, not to the place they happen to
		// be. The camera and the drag controller are the game's own, spawned once at start-up: a chunk that happened to
		// cover their position (the dungeon's does) would detach and save them, and restoring it would add a second one.
		positionEntities = engine.getEntitiesFor(Family.one(Position.class)
				.exclude(Player.class, CameraControl.class, WeaponSensor.class, DragController.class).get());
	}

	@Override
	public void removedFromEngine(Engine engine) {
		super.removedFromEngine(engine);
	}

	@Override
	public void update(float deltaTime) {
		frame++;
		updateLoad(entities);
		updateStall();
	}

	/**
	 * True while the simulation is held because a chunk the players are about to need is not ready (see
	 * {@link #REQUIRED_RADIUS}). Also in {@code GameLoopState.worldStalled}, and signalled by {@code GameEvents.worldStalled}.
	 */
	public boolean isStalled() {
		return stalled;
	}

	/**
	 * The buffer guard. The required set is the 3x3 chunks around each player's chunk (or around its placement target
	 * while it waits to be placed), clamped to the space. When any of them is not ready (attached, entities in the
	 * engine) the simulation is held and those chunks jump the job queue; it runs again by itself once they are in.
	 * The menu space and a world without players never stall.
	 */
	private void updateStall() {
		boolean stall = false;
		if (space.kind != Space.Kind.MENU) {
			for (int i = 0; i < entities.size(); i++) {
				Vector2 focus = focusPoint(entities.get(i));
				int fx = MathUtils.clamp(MathUtils.floor(focus.x / space.chunkWidth), 0, space.chunksX - 1);
				int fy = MathUtils.clamp(MathUtils.floor(focus.y / space.chunkHeight), 0, space.chunksY - 1);
				int x1 = Math.min(space.chunksX - 1, fx + REQUIRED_RADIUS), y1 = Math.min(space.chunksY - 1, fy + REQUIRED_RADIUS);
				for (int cx = Math.max(0, fx - REQUIRED_RADIUS); cx <= x1; cx++) {
					for (int cy = Math.max(0, fy - REQUIRED_RADIUS); cy <= y1; cy++) {
						if (isChunkReady(cx, cy)) continue;
						stall = true;
						demand(cx, cy);
					}
				}
			}
		}
		if (stall == stalled) return;
		stalled = stall;
		if (gameEngine != null) {
			gameEngine.loop.worldStalled = stall;
			gameEngine.events.worldStalled.dispatch(stall);
		}
	}

	/** Makes sure a required chunk is being built, and that its job (or the save it waits for) runs first. */
	private void demand(int cx, int cy) {
		long key = chunkKey(cx, cy);
		ChunkTicket ticket = tickets.get(key);
		if (ticket != null) {
			ticket.urgent = true;
			return;
		}
		ChunkState state = states.get(key);
		if (state == null) {
			requestChunk(cx, cy, true);
		} else if (state == ChunkState.SAVING) {
			for (int i = 0; i < saveJobs.size; i++) {
				if (saveJobs.get(i).saves(space, cx, cy)) saveJobs.get(i).prioritize();
			}
		}
	}

	/** Where streaming is centred for a player: its pending placement target if it has one, else its position. */
	private Vector2 focusPoint(Entity e) {
		PlaceAtStartPoint place = placeM.get(e);
		if (place != null && place.hasTarget) return focusTmp.set(place.x, place.y);
		return focusTmp.set(posM.get(e).pos);
	}

	private void updateLoad(ImmutableArray<Entity> entityList) {
		// The menu map is attached by hand and never streams.
		if (space.kind == Space.Kind.MENU) return;
		focusChunks.clear();
		for (int i = 0; i < entityList.size(); i++){
			Vector2 focus = focusPoint(entityList.get(i));
			int cx = MathUtils.clamp(MathUtils.floor(focus.x / space.chunkWidth), 0, space.chunksX - 1);
			int cy = MathUtils.clamp(MathUtils.floor(focus.y / space.chunkHeight), 0, space.chunksY - 1);
			focusChunks.add(cx);
			focusChunks.add(cy);
		}
		if (focusChunks.size == 0){
			// Nobody to follow: a single-chunk space still needs its chunk.
			if (space.chunksX * space.chunksY == 1) requestChunk(0, 0);
			return;
		}

		// Unload chunks that are outside the unload radius of every focus point.
		tmpKeys.clear();
		LongMap.Keys loadedKeys = maps.keys();
		while (loadedKeys.hasNext) tmpKeys.add(loadedKeys.next());
		for (int i = 0; i < tmpKeys.size; i++){
			long key = tmpKeys.get(i);
			Map loaded = maps.get(key);
			// A chunk whose entities are still being added is not saved half-built.
			if (!loaded.entitiesReady) continue;
			if (!withinRadius(keyChunkX(key), keyChunkY(key), UNLOAD_RADIUS_X, UNLOAD_RADIUS_Y)) unloadChunk(key);
		}

		// Load what is missing inside the load radius.
		for (int i = 0; i < focusChunks.size; i += 2){
			int fx = focusChunks.get(i), fy = focusChunks.get(i + 1);
			int x0 = Math.max(0, fx - LOAD_RADIUS_X), x1 = Math.min(space.chunksX - 1, fx + LOAD_RADIUS_X);
			int y0 = Math.max(0, fy - LOAD_RADIUS_Y), y1 = Math.min(space.chunksY - 1, fy + LOAD_RADIUS_Y);
			for (int cx = x0; cx <= x1; cx++)
				for (int cy = y0; cy <= y1; cy++)
					requestChunk(cx, cy);
		}
	}

	private boolean withinRadius(int cx, int cy, int radiusX, int radiusY) {
		for (int i = 0; i < focusChunks.size; i += 2){
			if (Math.abs(cx - focusChunks.get(i)) <= radiusX && Math.abs(cy - focusChunks.get(i + 1)) <= radiusY)
				return true;
		}
		return false;
	}

	private FileHandle chunkFile(int cx, int cy, String ext) {
		return space.chunkFile(definition().folder, cx, cy, ext);
	}

	private Map newGameMap;

	private boolean newGameScreen;

	/** Unloads every streamed chunk of the active space (saving them). The menu map is never saved. */
	private void unloadAll() {
		tmpKeys.clear();
		LongMap.Keys loadedKeys = maps.keys();
		while (loadedKeys.hasNext) tmpKeys.add(loadedKeys.next());
		for (int i = 0; i < tmpKeys.size; i++) unloadChunk(tmpKeys.get(i));
	}

	private void detach(Map map) {
		engine.removeEntityNoPool((PooledEntity) map.mapEntity);
		map.mapEntity = null;
	}

	/** Detaches and saves one chunk of the active space. Streaming does this by itself; exposed for tests and tools. */
	public void unloadChunk(int cx, int cy) {
		unloadChunk(chunkKey(cx, cy));
	}

	private void unloadChunk(long key) {
		Map map = maps.remove(key);
		if (map == null) return;
		detach(map);
		if (map == newGameMap){
			states.remove(key);
			return;
		}
		int cx = keyChunkX(key), cy = keyChunkY(key);
		// The save job's prepare: detach the chunk's entities too. From here on nothing in the engine references the
		// chunk or them, so the job may write them on the worker thread while the game carries on.
		Array<PooledEntity> saveEntities = Pools.obtain(entityArrayClass);
		removeEntitiesForPosition(map.offset, map.width, map.height, saveEntities);
		states.put(key, ChunkState.SAVING);
		SaveChunkJob save = new SaveChunkJob(this, engine, space, cx, cy, map, saveEntities, chunkFile(cx, cy, "map"),
				chunkFile(cx, cy, "ent"));
		saveJobs.add(save);
		workSys.submit(save);
	}

	private final Class<? extends Array> entityArrayClass = new Array<PooledEntity>().getClass();

	private final Array<Entity> inPlaceEntities = new Array<Entity>();

	/** Entities saved with a chunk: those inside its rectangle, inclusive low edges and exclusive high edges. */
	private void collectEntitiesInRect(Vector2 offset, int width, int height, Array<? super PooledEntity> list) {
		list.clear();
		for (int i = 0; i < positionEntities.size(); i++){
			Entity e = positionEntities.get(i);
			Vector2 pos = posM.get(e).pos;
			if (pos.x >= offset.x && pos.y >= offset.y && pos.x < offset.x + width && pos.y < offset.y + height && playerM.get(e) == null){
				list.add((PooledEntity) e);
			}
		}
	}

	/** Detaches the non-player entities inside the rectangle: inclusive low edges, exclusive high edges. */
	private void removeEntitiesForPosition(Vector2 offset, int width, int height,
			Array<PooledEntity> list) {
		collectEntitiesInRect(offset, width, height, list);
		// Detach after the scan: removal can reorder the live family list.
		for (int i = 0; i < list.size; i++) engine.removeEntityNoPool(list.get(i));
	}

	/**
	 * Writes every loaded chunk of the active space to disk <b>in place</b>: the chunks and their entities stay attached
	 * and live, nothing is detached or freed. Synchronous. For pausing and disposing, where the game may keep running
	 * (Android resume). Chunks still being built are skipped, so settle the workers first
	 * ({@code WorkerSystem.drainAll}). The menu space is never saved.
	 * @return the number of chunks written
	 */
	public int saveLoadedChunks() {
		if (space.kind == Space.Kind.MENU || definition() == null || definition().folder == null) return 0;
		int saved = 0;
		LongMap.Keys loadedKeys = maps.keys();
		while (loadedKeys.hasNext){
			long key = loadedKeys.next();
			Map map = maps.get(key);
			int cx = keyChunkX(key), cy = keyChunkY(key);
			if (!map.entitiesReady){
				Gdx.app.error(TAG, "Not saving chunk " + cx + "," + cy + " of " + space + ": still being built");
				continue;
			}
			collectEntitiesInRect(map.offset, map.width, map.height, inPlaceEntities);
			try {
				ChunkIO.writeMap(chunkFile(cx, cy, "map"), map);
				ChunkIO.writeEntities(chunkFile(cx, cy, "ent"), inPlaceEntities);
				saved++;
			} catch (IOException e) {
				Gdx.app.error(TAG, "Could not save chunk " + cx + "," + cy + " of " + space + ": " + e);
			}
		}
		inPlaceEntities.clear();
		return saved;
	}

	/** Picks the generator for the active space: the one place that knows which space kind is built how. */
	private WorldJob generationJob(ChunkTicket ticket) {
		switch (space.kind){
		case DUNGEON:
			return new DungeonLevelJob(this, engine, ticket, definition(), space.dungeonId, space.level);
		case SURFACE:
			return new SurfaceChunkJob(this, engine, ticket, surfaceGenerator());
		default:
			throw new GdxRuntimeException("No generator for the " + space.kind + " space");
		}
	}

	/**
	 * Starts loading or generating a chunk unless it is already loading, loaded or still being saved. A chunk is loaded
	 * when its {@code .map} file exists and is valid; only otherwise is it generated.
	 */
	private void requestChunk(int cx, int cy){
		requestChunk(cx, cy, false);
	}

	private void requestChunk(int cx, int cy, boolean urgent){
		long key = chunkKey(cx, cy);
		if (states.get(key) != null) return;
		if (!space.inBounds(cx, cy)) return;
		Integer retryAt = retryAtFrame.get(key);
		if (retryAt != null){
			if (frame < retryAt) return;
			retryAtFrame.remove(key);
		}
		Map map = obtainChunk();
		map.offset.set(cx * space.chunkWidth, cy * space.chunkHeight);
		ChunkTicket ticket = new ChunkTicket(space, cx, cy, map);
		ticket.urgent = urgent;
		tickets.put(key, ticket);
		// Only whether the file exists: reading its header here cost 10-40 ms of main thread per chunk (file open). The load
		// job validates it on the worker thread and, for an unusable file, sets it aside so that the retry generates.
		boolean load = chunkFile(cx, cy, "map").exists();
		states.put(key, load ? ChunkState.LOADING : ChunkState.GENERATING);
		try {
			if (load) workSys.submit(new LoadChunkJob(this, engine, ticket, chunkFile(cx, cy, "map"), chunkFile(cx, cy, "ent")));
			else workSys.submit(generationJob(ticket));
		} catch (RuntimeException e) {
			// prepare() failed: nothing was queued, so give the chunk back instead of leaving it half requested.
			dropChunk(ticket);
			throw e;
		}
	}

	/** The surface generator of the current world; one per world seed. */
	public SurfaceGenerator surfaceGenerator() {
		long seed = definition().seed;
		if (surfaceGenerator == null || surfaceGenerator.worldSeed != seed) surfaceGenerator = new SurfaceGenerator(seed);
		return surfaceGenerator;
	}

	public float getHeight(int x){
		return getHeight(x, 0, 1f);
	}
	public SimplexNoise simplexNoise;

	private final com.niz.app.WorldSession session;

	public OverworldSystem(com.niz.app.WorldSession session) {
		this.session = session;
		this.states = statesFor(space);
	}

	public WorldDefinition definition() { return session.definition(); }

	/**
	 * Terrain height at {@code x} for parallax layer {@code z}, scaled by {@code factor}. A pure function of the active
	 * space, so the parallax previews exactly what the generators use.
	 */
	public float getHeight(int x, int z, float factor){
		if (space.kind == Space.Kind.SURFACE) return surfaceHeight(x, z, factor);

		// Menu and dungeons: the original formula. Outside the 256-wide range the height continues as a slope.
		int width = space.widthTiles();
		if (x < 0 )return getHeight(0, z, factor) + x ;
		if ( x / factor >= width){
			return getHeight((int) (width * factor -1), z, factor)
					-( x/factor - (int) (width -1))*factor
					;
		}

		float px = x;
		px /= factor;
		x = (int) px;

		float multiplier = 16f, xmultiplier = 1f/64f, zMultiplier = 1f/16f;
		float noise = 0f;
		noise += simplexNoise.noise(x * xmultiplier, z * zMultiplier) * multiplier;

		noise += multiplier;
		noise += space.heightBase;
		return (noise ) * factor ;
	}

	/**
	 * Surface terrain height: a pure function of {@code (x, z, factor)} and the world seed, whatever space is active.
	 * One implementation, shared with the surface generator ({@link SurfaceGenerator#height}).
	 */
	private float surfaceHeight(int x, int z, float factor) {
		return SurfaceGenerator.height(simplexNoise, x, z, factor);
	}

	/**
	 * Attaches a finished chunk (generated or loaded). The chunk's offset must already be set. Also the entry point
	 * for tests that inject a hand-made map.
	 */
	public void onFinishedMap(int cx, int cy, Map map) {
		map.duplicateRenderL = map.duplicateRenderR = false;
		long key = chunkKey(cx, cy);
		states.put(key, ChunkState.LOADED);
		maps.put(key, map);
		map.skyLit = space.kind == Space.Kind.SURFACE;
		map.wrapsRender = space.chunksX == 1;
		EntityFactory.spawnMapChunk(engine, map, mapSystem);
		// The sky light of the chunk under it reads this chunk's tiles.
		Map below = maps.get(chunkKey(cx, cy - 1));
		if (below != null) below.setDirtyAll();
	}

	/**
	 * A chunk job's commit: attaches the chunk it built, unless the player left the space meanwhile (then the map is
	 * handed back and nothing is attached).
	 * @return true if the chunk was attached and the job should carry on with the chunk's entities
	 */
	public boolean onFinishedMap(ChunkTicket ticket) {
		if (ticket.cancelled || ticket.closed || !ticket.space.sameAs(space)) {
			dropChunk(ticket);
			return false;
		}
		onFinishedMap(ticket.cx, ticket.cy, ticket.map);
		return true;
	}

	/**
	 * Ends a chunk job that was cancelled (or whose space is no longer active) before its map was attached: frees the
	 * map and forgets the request. Safe to call more than once, and for tickets that were already settled.
	 */
	public void dropChunk(ChunkTicket ticket) {
		if (ticket.closed) return;
		ticket.closed = true;
		ticket.cancelled = true;
		long key = chunkKey(ticket.cx, ticket.cy);
		if (tickets.get(key) == ticket) tickets.remove(key);
		LongMap<ChunkState> table = statesFor(ticket.space);
		ChunkState state = table.get(key);
		if (state == ChunkState.GENERATING || state == ChunkState.LOADING) table.remove(key);
		forgetIfIdle(ticket.space, table);
		engine.freeComponent(ticket.map);
	}

	/** The chunk of a job's ticket has its entities in the engine now (see {@link #onChunkEntitiesReady(int, int)}). */
	public void onChunkEntitiesReady(ChunkTicket ticket) {
		if (ticket.cancelled || ticket.closed) return;
		ticket.closed = true;
		long key = chunkKey(ticket.cx, ticket.cy);
		if (tickets.get(key) == ticket) tickets.remove(key);
		onChunkEntitiesReady(ticket.cx, ticket.cy);
	}

	/**
	 * Cancels every chunk job of the active space that has not committed. A job still computing may stop early; every
	 * job's commit drops its map instead of attaching it (see {@link #onFinishedMap(ChunkTicket)}).
	 */
	private void cancelPendingJobs() {
		LongMap.Values<ChunkTicket> pending = tickets.values();
		while (pending.hasNext()) pending.next().cancelled = true;
		tickets.clear();
	}

	/**
	 * A chunk job's computation threw (it logged why): hands the chunk back and forgets the request, so streaming asks for
	 * it again after {@link #RETRY_AFTER_FRAMES} updates. Nothing of it was attached or spawned.
	 */
	public void chunkJobFailed(ChunkTicket ticket) {
		boolean open = !ticket.closed;
		dropChunk(ticket);
		if (open && ticket.space.sameAs(space)) retryAtFrame.put(chunkKey(ticket.cx, ticket.cy), frame + RETRY_AFTER_FRAMES);
	}

	/** Tiles of cover over a tile that still let some sky light through. */
	public static final int SKY_REACH = 8;
	/** Sky light is measured in 0..SKY_LEVELS. */
	public static final int SKY_LEVELS = 15;

	/**
	 * True when light from the sky passes through a tile: no block, no back wall. Above the top of the space is open
	 * sky; a chunk that is not loaded counts as covered, like {@link #getBlock} reports stone there.
	 * @param hint a chunk to try first, or null
	 */
	private boolean isSkyOpen(Map hint, int x, int y) {
		if (y >= space.heightTiles()) return true;
		Map map = hint;
		if (map == null || x < map.offset.x || y < map.offset.y || x >= map.offset.x + map.width
				|| y >= map.offset.y + map.height) {
			map = getMapFor(x, y);
			if (map == null) return false;
		}
		int index = (y - (int) map.offset.y) + (x - (int) map.offset.x) * map.width;
		return (map.tiles[index] & Map.ID_MASK) == 0 && map.backTiles[index] == 0;
	}

	/**
	 * Sky light reaching the tile {@code (x, y)}, from 0 to {@link #SKY_LEVELS}: full when the tile above is open to the
	 * sky, less for each covering tile (block or back wall) over it, none under {@link #SKY_REACH} or more.
	 * @param map the chunk that holds the tile, to save lookups, or null
	 */
	public int skyLevel(Map map, int x, int y) {
		for (int d = 0; d < SKY_REACH; d++) {
			if (isSkyOpen(map, x, y + 1 + d)) return (SKY_REACH - d) * SKY_LEVELS / SKY_REACH;
		}
		return 0;
	}

	/** True when the active space is lit from above (the surface): see {@link #skyLevel}. */
	public boolean hasSky() {
		return space.kind == Space.Kind.SURFACE;
	}

	/** Chunk lookup for the parallax, which only knows an x. Uses the bottom chunk row. */
	public Map getMapForX(int x) {
		return getMapFor(x, 0);
	}

	/** A chunk's save job has committed both files: the chunk may be loaded again. */
	public void onFinishedSave(Space savedSpace, Map map, int cx, int cy) {
		for (int i = saveJobs.size - 1; i >= 0; i--) {
			if (saveJobs.get(i).saves(savedSpace, cx, cy)) saveJobs.removeIndex(i);
		}
		LongMap<ChunkState> table = statesFor(savedSpace);
		table.remove(chunkKey(cx, cy));
		forgetIfIdle(savedSpace, table);
		engine.freeComponent(map);
	}

	/** The chunk's entities (generated or loaded) are now in the engine. */
	public void onChunkEntitiesReady(int cx, int cy) {
		Map map = maps.get(chunkKey(cx, cy));
		if (map != null) map.entitiesReady = true;
	}

	/** State of a chunk of the active space, or null when it is not loaded. */
	public ChunkState chunkState(int cx, int cy) {
		return states.get(chunkKey(cx, cy));
	}

	/**
	 * Number of chunk states tracked across every space (generating, loading, loaded and saving). When the world is idle
	 * this equals {@link #size()}: a larger number is a leaked request or save.
	 */
	public int trackedChunks() {
		int total = 0;
		ObjectMap.Values<LongMap<ChunkState>> tables = statesBySpace.values();
		while (tables.hasNext()) total += tables.next().size;
		return total;
	}

	/** True when the chunk is attached and its entities are in the engine. */
	public boolean isChunkReady(int cx, int cy) {
		Map map = maps.get(chunkKey(cx, cy));
		return map != null && map.entitiesReady;
	}

	/** {@link #isChunkReady} for the chunk containing a world tile of the active space. */
	public boolean isChunkReadyAt(float x, float y) {
		if (x < 0 || y < 0) return false;
		return isChunkReady((int) x / space.chunkWidth, (int) y / space.chunkHeight);
	}

	/** True for a single-chunk space (a dungeon level) whose one chunk is ready: nothing more will appear in it. */
	public boolean isSpaceComplete() {
		return space.chunksX * space.chunksY == 1 && isChunkReady(0, 0);
	}

	public void printHeights(){
		String s = "";

		for (int i = 0; i < 1000; i++){
			s += getHeight(i, 0, 1f);
			s += "\n";
		}

		//Gdx.app.log(TAG, s);
	}

	private final Array<Entity> eArr = new Array<Entity>();
	private final ImmutableArray<Entity> entityList = new ImmutableArray<Entity>(eArr);

	public void startLoadingChunksFor(Array<PooledEntity> arr) {

		eArr.clear();
		eArr.addAll(arr);
		updateLoad(entityList);
		eArr.clear();
		workSys.setWaitToAddEntities(true);;
		workSys.addEntities(arr);
	}
	/** Number of loaded chunks. */
	public int size() {
		return maps.size;
	}

	public void setForNewGameScreen() {
		if (newGameScreen) throw new GdxRuntimeException("already on new game screen");
		newGameScreen = true;
		setSpace(Space.menu());
		if (newGameMap == null){
			newGameMap = engine.createComponent(Map.class).size(NEW_GAME_MAP_WIDTH, NEW_GAME_HEIGHT);
			for (int x = 0; x < 256; x++){
				for (int y = 0; y < 256; y++){
					newGameMap.setBG(x,  y, Blocks.STONE);
				}
			}
			for (int i = 0; i < NEW_GAME_MAP_WIDTH; i++){
				newGameMap.set(i,  0, Blocks.STONE + MathUtils.random(64));
				if (i <= AStar.PATHFINDING_X_START)newGameMap.set(i,  AStar.PATHFINDING_INITIAL_Y_OFFSET-1, Blocks.STONE);

			}
			for (int i = 0; i < AStar.PATHFINDING_WALL_HEIGHT; i++){
				newGameMap.set(0,  i + AStar.PATHFINDING_INITIAL_Y_OFFSET, Blocks.STONE);
			}
		}
		onFinishedMap(0, 0, newGameMap);
	}
	public void stopNewGameScreen(){
		newGameScreen = false;
		long key = chunkKey(0, 0);
		Map map = maps.get(key);
		if (map == null || map != newGameMap) return;
		maps.remove(key);
		states.remove(key);
		detach(map);
	}

	/**
	 * Makes {@code restored} the active space without unloading, saving or placing anyone. For restoring a saved game
	 * whose players are already positioned. The surface return position is restored with it.
	 */
	public void restoreSpace(Space restored, boolean hasReturn, float returnX, float returnY) {
		// A game saved on the surface restores through the same path: SURFACE chunks load from surface/ or are generated
		// by generationWorker, and streaming follows the restored player.
		setSpace(restored);
		hasSurfaceReturn = hasReturn;
		surfaceReturnX = returnX;
		surfaceReturnY = returnY;
	}

	public boolean hasSurfaceReturn() { return hasSurfaceReturn; }

	public float surfaceReturnX() { return surfaceReturnX; }

	public float surfaceReturnY() { return surfaceReturnY; }

	/** Remembers the surface door the players went in by, as where TO_SURFACE brings them back. */
	public void setSurfaceReturn(float x, float y) {
		hasSurfaceReturn = true;
		surfaceReturnX = x;
		surfaceReturnY = y;
	}

	/** The surface spawn point: the middle column of the world, two tiles above the terrain. */
	public Vector2 surfaceSpawn(Vector2 out) {
		int x = SurfaceGenerator.spawnX();
		return out.set(x, SurfaceGenerator.naturalTop(simplexNoise, x) + 2);
	}

	/**
	 * Where TO_SURFACE puts a traveller: next to the surface door they came in by (not on it, see
	 * {@link #DOOR_ARRIVAL_OFFSET}), or at the spawn point when they never entered a dungeon from the surface.
	 */
	public Arrival surfaceReturnArrival() {
		if (!hasSurfaceReturn){
			Vector2 spawn = surfaceSpawn(new Vector2());
			return Arrival.at(spawn.x, spawn.y);
		}
		return Arrival.at(surfaceReturnX + DOOR_ARRIVAL_OFFSET, surfaceReturnY);
	}

	/** Starts a new game: the players enter the surface at the spawn point, just above the terrain. */
	public void enterNewGameSpace() {
		Vector2 spawn = surfaceSpawn(new Vector2());
		travel(Space.surface(), Arrival.at(spawn.x, spawn.y));
	}

	/**
	 * Moves every player into another space: saves and unloads the current space's chunks (queued save jobs), switches
	 * space, and asks {@code PlaceAtStartSystem} to put the players down at {@code arrival} once the chunk they need is
	 * loaded. Streaming follows the pending target meanwhile.
	 */
	public void travel(Space destination, Arrival arrival){
		unloadAll();
		cancelPendingJobs();
		setSpace(destination);
		for (Entity e : playerEntities){
			PlaceAtStartPoint placer = engine.createComponent(PlaceAtStartPoint.class);
			placer.hasTarget = arrival.hasTarget;
			placer.index = arrival.index;
			placer.x = arrival.x;
			placer.y = arrival.y;
			e.add(placer);
			e.remove(Buckets.class);
			e.add(engine.createComponent(Buckets.class));
		}

		workSys.setWaitToAddEntities(true);
	}

	public void changeToRoomEditor() {
		travel(Space.dungeon(NEW_GAME_DUNGEON_ID, 0), Arrival.index(Arrival.TOP));
	}



	public boolean isNewGameScreen() {
		return newGameScreen;
	}
}
