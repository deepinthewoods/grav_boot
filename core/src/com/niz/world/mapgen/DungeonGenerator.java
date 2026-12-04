package com.niz.world.mapgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.IntMap;
import com.niz.world.blocks.BlockDefinition;
import com.niz.world.blocks.Blocks;
import com.niz.world.map.Arrival;
import com.niz.world.map.Map;
import com.niz.world.room.BlockDistribution;
import com.niz.world.room.BlockDistributionArray;
import com.niz.world.room.Dist;
import com.niz.world.room.Room;

/**
 * One dungeon level, generated from the world seed, the dungeon id and the level alone: the room-based layout of the old
 * {@code AAgentBuildMap} plus the monster-spawn markers of the old {@code AGenerateEntities}, as one pure computation.
 *
 * <p>It is built to run on the world-job thread. It touches only its own state, the {@link Map} it fills (not attached
 * to the world yet, so {@code Map.get} and {@code Map.setLocal} never leave it), its own {@link Random}, and the shared
 * {@link Room}s of the catalog, which it only reads. It uses no engine, no {@code EntityFactory}, no pools, no
 * {@code MathUtils.random}, no logging, and not libGDX's {@code Array.sort} (its static sorter is not thread-safe).
 * Entities are not created: every one it wants is a {@link Spawn} record in {@link #spawns()}, in the order the old
 * generator spawned them, for the job's commit to execute on the main thread. Things it would log are collected in
 * {@link #messages()}.
 */
public final class DungeonGenerator {

	/** Kind of an entity the generated level needs. */
	public enum SpawnKind {
		/** Position only: a room-authored marker. */
		ROOM_MARKER,
		/** A teleport door to the tile {@code (a, b)}. */
		DOOR,
		/** The sprite marking where a {@link #DOOR} arrives. */
		DOOR_ARRIVAL,
		/** The way down to level {@code b} of dungeon {@code a}. */
		LEVEL_EXIT,
		/** An arrival point with index {@code a} ({@link Arrival#TOP} or {@link Arrival#BOTTOM}). */
		LEVEL_ENTRANCE,
		/** The way up to level {@code b} of dungeon {@code a}. */
		LEVEL_UP,
		/** The way out of level 0 to the surface. */
		TO_SURFACE,
		/** A monster spawn marker of level {@code a}. */
		SPAWN_MARKER
	}

	/** A request for an entity, executed on the main thread when the level is attached. */
	public static final class Spawn {
		public final SpawnKind kind;
		public final float x, y;
		public final int a, b;

		Spawn(SpawnKind kind, float x, float y, int a, int b) {
			this.kind = kind;
			this.x = x;
			this.y = y;
			this.a = a;
			this.b = b;
		}

		@Override
		public String toString() {
			return kind + "(" + x + "," + y + "," + a + "," + b + ")";
		}
	}

	private static final int TOTAL_ROOMS_TARGET = 20;
	private static final int MAIN_PATH_COMPARES = 15;

	public static final int SECONDARY_ROOM_SEGMENT_SIZE = 6;
	public static final int SECONDARY_ROOM_TRIES = 40;

	private static final int NUMBER_OF_ROOMS_TO_COMPARE = 15;
	private static final int BIG_ROOM_TRIES = 30;
	private static final int END_ROOM_TRIES = 60;
	private static final int MEDIUM_ROOMS_AMOUNT = 8;
	/** Rows at the top of the level that no room may use. */
	public static final int TOP_FREE_SPACE = 40;

	public enum DistanceType {
		START_TO_END_DIST
		, TOTAL_AREA
		, CLOSEST_TO_END_ROOM
	}

	private RoomEntry baseStartRoom;
	private int baseStartExitIndex;
	private RoomEntry endRoom;
	private int shortestDistance;
	private RoomEntry oldBaseStartRoom;
	private int slopeAid, slopeBid;

	/** The state machine's step, see {@link #step}. */
	private int phase;
	private boolean finished;
	/** 0..1, written while generating (worker thread), read by the progress bar. */
	private volatile float progress;

	private final Map map;
	private final long worldSeed;
	private final int dungeonId;
	private final int z;
	private final boolean hasNextLevel;
	private final BlockDefinition[] defs;
	/** The first row of each column that is sky: above it the generator carves everything away. */
	private final int[] skyTop;
	private final List<Spawn> spawns = new ArrayList<Spawn>();
	private final List<String> messages = new ArrayList<String>();

	private int teleportDiameter = 50;
	private Array<RoomEntry> main = new Array<RoomEntry>(true, 16), branch = new Array<RoomEntry>(true, 16)
			, base = new Array<RoomEntry>(true, 16);
	private boolean expand = true, twoBlocksHigh = true;
	private long seed;
	private boolean skipResetSeed;
	private int[] pathDistance = new int[18];
	private int[] sidePathIndices = new int[18];

	private boolean mainPathDone;
	private int retries;
	private Array<Room> rooms, bigRooms, smallRooms, startRooms, endRooms;
	private Random r;
	private int mainPathIndex;
	private int sidePathIndex;
	private int totalIterations;
	private int blockAid;
	private int blockBid;

	/**
	 * @param map a fresh, unattached map of the whole level
	 * @param small the catalog's rooms for the level's four tags; copies are fine, the rooms themselves are only read
	 * @param hasNextLevel whether the level has a way down
	 * @param defs the block definitions ({@code MapSystem.defs}), read to find solid ground for spawn markers
	 * @param skyTop per column, the first row that is sky ({@code (int) height(x) + 1})
	 */
	public DungeonGenerator(Map map, long worldSeed, int dungeonId, int z, Array<Room> small, Array<Room> big,
			Array<Room> start, Array<Room> end, boolean hasNextLevel, BlockDefinition[] defs, int[] skyTop) {
		this.map = map;
		this.worldSeed = worldSeed;
		this.dungeonId = dungeonId;
		this.z = z;
		this.smallRooms = small;
		this.bigRooms = big;
		this.startRooms = start;
		this.endRooms = end;
		this.hasNextLevel = hasNextLevel;
		this.defs = defs;
		this.skyTop = skyTop;
	}

	/** The entities the level needs, in the order they are to be created. Complete once {@link #generate} returned. */
	public List<Spawn> spawns() {
		return spawns;
	}

	/** What the generator would have logged. Complete once {@link #generate} returned. */
	public List<String> messages() {
		return messages;
	}

	public float progress() {
		return progress;
	}

	/** Builds the whole level into the map, then adds the monster-spawn markers. */
	public void generate() {
		begin();
		while (!finished) step();
		addSpawnMarkers();
		progress = 1f;
	}

	/** Everything below draws from this one Random, seeded from the level alone: no global randomness. */
	private void begin() {
		phase = 0;
		sidePathIndex = 0;
		long levelSeed = Seeds.levelSeed(worldSeed, dungeonId, z);
		r = new Random(levelSeed);
		seed = Seeds.mix(levelSeed, 0x5EEDL);
		mainPathIndex = 0;
		mainPathDone = false;
		endRoom = null;
		rooms = smallRooms;
		RoomEntry re = new RoomEntry();
		int index = r.nextInt(startRooms.size);
		re.room = startRooms.get(index);
		totalIterations = 0;
		re.offset.set(map.width/2, map.height/2);
		base.add(re);
		//re.teleportOut[0] = true;
		int a = r.nextInt(7), b = a;
		//a = 7;/////////
		while (b == a)
			b = r.nextInt(7);

		blockAid = 1024+64 * a;
		blockBid = 1024+64 * a;
		slopeAid = Blocks.SLOPE + 64 * a;
		slopeBid = Blocks.SLOPE + 64 * b;
	}

	/**
	 * Monster spawn markers: random spots of open floor, from a Random seeded from the level (and not the layout's), so
	 * that the same level always gets the same markers.
	 */
	private void addSpawnMarkers() {
		Random random = new Random(Seeds.mix(Seeds.levelSeed(worldSeed, dungeonId, z), 0xE17L));
		int count = 0;
		int targetMobs = 25;//
		int mobCount = 0;
		GridPoint2 pt = new GridPoint2();
		while (count < 10000 && mobCount < targetMobs){
			pt.set(random.nextInt(map.width), random.nextInt(map.height-TOP_FREE_SPACE-1));
			if (isValidBlock(pt)){
				mobCount++;
				spawns.add(new Spawn(SpawnKind.SPAWN_MARKER, pt.x + .5f, pt.y + .25f, z, 0));
			}
			count++;
		}
	}

	/** A tile of the level, 0 (air) outside it: what {@code Map.get} answers for a map that is not attached. */
	private int tileAt(int x, int y) {
		if (x < 0 || y < 0 || x >= map.width || y >= map.height) return 0;
		return map.tiles[y + x * map.width];
	}

	private boolean isValidBlock(GridPoint2 pt) {
		boolean valid = false;
		int block = tileAt(pt.x, pt.y);
		int blockDown = tileAt(pt.x, pt.y-1);
		int blockUp = tileAt(pt.x, pt.y+1);
		block &= Map.ID_MASK;
		blockDown &= Map.ID_MASK;
		blockUp &= Map.ID_MASK;
		block >>= Map.ID_BITS;
		blockUp >>= Map.ID_BITS;
		blockDown >>= Map.ID_BITS;
		BlockDefinition d = defs[blockDown];
		BlockDefinition u = defs[blockUp];
		BlockDefinition b = defs[block];
		if (block == Blocks.AIR && d.isSolid && blockUp == Blocks.AIR) valid = true;

		return valid;
	}

	/** One step of the generator; see the {@code phase} cases. */
	private void step() {
		//int x = phase / map.width;
		//x += map.offset.x;
		//if (phase == 5) Gdx.app.log(TAG, "tick "+phase + " " + main.get(0).room.flipped);

		//float height = overworld.getHeight(x, z, 1f);
		//for (int x = 0; x < map.width; x++)

		RoomEntry re;
		switch (phase){
			case 0:
				retries++;
				clear();
				phase++;
				//rooms = smallRooms;
				if (skipResetSeed){
					skipResetSeed = false;
				} else {
					r.setSeed(seed + mainPathIndex + (sidePathIndex * 2323));
					teleportDiameter = 10;
				}
				break;
			case 1:
				writeToMap(base, 1024);
				main.clear();
				baseStartRoom = getNextAvailableBaseRoom();
				baseStartExitIndex = baseStartRoom.getNextUnusedUnFilteredExitIndex();
				if (baseStartRoom == null) throw new GdxRuntimeException("ar null ");
				main.add(baseStartRoom);
				phase++;
				break;
			case 2://make small rooms
				rooms = smallRooms;
				boolean done = makeRooms(4 * TOTAL_ROOMS_TARGET, TOTAL_ROOMS_TARGET/MEDIUM_ROOMS_AMOUNT+1, false, false);
				if (done){
					phase++;
				}
				else {
					//main.clear();
					phase = 0;
					skipResetSeed = true;

				}

				break;
			case 3://big room + distance heuristic
				//Gdx.app.log(TAG, "expand");
				rooms = bigRooms;
				done = false;

				done = makeRooms(BIG_ROOM_TRIES, 1, false, false);
				if (done){
					retries = 0;
					phase = 0;
					rooms = smallRooms;
					int dist = getDistance(main, DungeonGenerator.DistanceType.TOTAL_AREA);
					//dist = numberOfTeleports(main);
					boolean greater = false;
					pathDistance [mainPathIndex] = dist;
					//mainPathIndex++;
					if (mainPathDone){
						phase = 4;
						//Gdx.app.log(TAG, "main path done" + phase);
						break;
					}
					if (mainPathIndex++ >= MAIN_PATH_COMPARES-1){
						int shortestIndex = 0;
						int shortestDistance = pathDistance[0];
						for (int i = 1; i < MAIN_PATH_COMPARES; i++){
							if (pathDistance[i] > shortestDistance ){
								shortestIndex = i;
								shortestDistance = pathDistance[i];
							}
						}
						phase = 0;
						mainPathIndex = shortestIndex;
						mainPathDone = true;
					}
					//phase++;
				} else{
					//Gdx.app.log(TAG, "RETRY BIGROOM" + main.size);
					phase = 0;
					skipResetSeed = true;
				}
				//phase++;
				break;

			case 4://move current path to base
				//RoomEntry ex = baseStartRoom;
				//int exInd = ex.getNextUnusedUnFilteredExitIndex();
				baseStartRoom.exitsUsed[baseStartExitIndex] = true;
				main.removeIndex(0);
				base.addAll(main);
				phase = 0;
				mainPathIndex = 0;
				sidePathIndex++;
				retries = 0;
				if (base.size > TOTAL_ROOMS_TARGET) {
					phase = 5;

				}
				break;

			case 5://end room
				//Gdx.app.log(TAG, "end room try");
				clear();
				writeToMap(base, 1024);
				main.clear();
				baseStartRoom = getNextAvailableBaseRoom();
				baseStartExitIndex = baseStartRoom.getNextUnusedUnFilteredExitIndex();
				if (baseStartRoom == null) throw new GdxRuntimeException("ar null ");
				main.add(baseStartRoom);

				rooms = endRooms;
				done = makeRooms(END_ROOM_TRIES, 1, false, false);
				if (done){
					phase++;
					RoomEntry end = main.peek();
					//Gdx.app.log(TAG, "end room done "+ end.room.blocks.length);

					main.peek().markAllExitsUsed();
					endRoom = main.peek();
				}
				else {
					/*main.clear();
					baseStartRoom = getNextAvailableBaseRoom();
					if (baseStartRoom == null) throw new GdxRuntimeException("ar null ");
					main.add(baseStartRoom);
					main.peek().teleportOut[main.peek().getNextUnusedUnFilteredExitIndex()] = true;//*/
					//Gdx.app.log(TAG, "RETRY" + this.base.size + "  " + mainPathIndex + "  " + retries);
				}


				break;
			case 6://move current path to base
				main.removeIndex(0);
				base.addAll(main);
				baseStartRoom.exitsUsed[baseStartExitIndex] = true;
				phase = 7;//55;//
				mainPathDone = false;
				mainPathIndex = 0;
				sidePathIndex = 0;
				break;
			case 7://secondary/filtered rooms start
				clear();
				writeToMap(base, 1024);
				main.clear();
				baseStartRoom = getNextAvailableRoom();

				if (baseStartRoom == null) {
					phase = 55;
					//Gdx.app.log(TAG, "done with secondary rooms");
					break;
				}
				if (baseStartRoom != oldBaseStartRoom){
					//Gdx.app.log(TAG, "change start room" + baseStartRoom.stepsFromMainPath);
					oldBaseStartRoom = baseStartRoom;
				}
				//Gdx.app.log(TAG, "start room = " + baseStartRoom.offset + " end room +" + endRoom.offset);
				baseStartExitIndex = baseStartRoom.getNextUnusedExitIndex();
				main.add(baseStartRoom);
				if (skipResetSeed){
					skipResetSeed = false;
					throw new GdxRuntimeException("should never be skipped");
				} else
				{
					long sed = seed + mainPathIndex*37 + (sidePathIndex * 2323);
					r.setSeed(sed);
					//if (mainPathDone)
					//Gdx.app.log(TAG, "start room = " + mainPathIndex + "  seed " + sed+baseStartRoom.offset);
				}
				teleportDiameter = 10;
				phase++;
				break;
			case 8://secondary rooms
				rooms = smallRooms;
				done = makeRooms(SECONDARY_ROOM_TRIES, SECONDARY_ROOM_SEGMENT_SIZE, mainPathDone, true);
				//if (!done) Gdx.app.log(TAG, "failed secondary room" + mainPathIndex);
				//if (done){
					phase++;

				//} else {
				//	sidePathIndex++;
				//	phase = 7;
				//}
				retries++;
				break;
			case 9://end of secondary room + dist heuristic
				retries = 0;
				phase = 7;
				rooms = smallRooms;
				int dist = roomDistance(endRoom, main.peek());;//getDistance(main, DistanceType.CLOSEST_TO_END_ROOM);//
				//dist = numberOfTeleports(main);
				if (main.size < SECONDARY_ROOM_SEGMENT_SIZE-1) dist = 20000;
				//Gdx.app.log(TAG, "made sec rooms " + baseStartRoom.offset + roomDistance(endRoom, main.peek()) + main.peek().offset);
				boolean greater = false;
				pathDistance [mainPathIndex] = dist;
				sidePathIndices[mainPathIndex] = sidePathIndex;
				//mainPathIndex++;
				if (mainPathDone){
					baseStartRoom.exitsUsed[baseStartExitIndex] = true;
					//int currentDistance = roomDistance(endRoom, main.peek());
					phase = 10;
					//Gdx.app.log(TAG, "side path done" + currentDistance + "  " + main.size);
					//if (shortestDistance != currentDistance) throw new GdxRuntimeException("reproduce with seed error" + (shortestDistance - currentDistance));
					break;
				}
				if (mainPathIndex++ >= pathDistance.length-1){
					int shortestIndex = -1, shortestSidePathIndex = 0;
					shortestDistance = 10000;
					for (int i = 0; i < pathDistance.length; i++){
						if (pathDistance[i] < shortestDistance){
							shortestIndex = i;
							shortestDistance = pathDistance[i];
							shortestSidePathIndex = sidePathIndices[i];
						}
					}
					phase = 7;
					mainPathIndex = shortestIndex;
					sidePathIndex = shortestSidePathIndex;
					mainPathDone = true;
					int currentDistance = roomDistance(endRoom, baseStartRoom);
					//Gdx.app.log(TAG, "shortest " + shortestDistance + " current " + currentDistance + " path ind " + mainPathIndex + " "+baseStartRoom.offset);
					if ((shortestDistance >= currentDistance && baseStartRoom.stepsFromMainPath > TOTAL_ROOMS_TARGET) || mainPathIndex == -1){
						//teleport straight to end room
						//RoomEntry room = main.peek();
						baseStartRoom.exitsUsed[baseStartExitIndex] = true;
						baseStartRoom.next[baseStartExitIndex] = endRoom;
						baseStartRoom.teleportOut[baseStartExitIndex] = true;
						//Gdx.app.log(TAG, "FINISH SECONDARY PATH" + currentDistance + baseStartRoom.offset + (mainPathIndex == -1?" CUT SHORT":""));
						main.clear();
						main.add(baseStartRoom);
						phase = 10;
						mainPathDone = false;
					}
				}
				break;
			case 10://move current path to base
				main.removeIndex(0);
				base.addAll(main);
				//if (main.size > 0)	Gdx.app.log(TAG, "move path to base " + main.size + " end " + main.peek().offset);
				//else Gdx.app.log(TAG, "move path to base " + main.size);
			/*if (main.size == 0){
				baseStartRoom.exitsUsed[baseStartExitIndex] = true;
				baseStartRoom.next[baseStartExitIndex] = endRoom;
				Gdx.app.log(TAG, "FINISH SECONDARY PATH 0 " + main.size + baseStartRoom.offset);
				//phase = 10;
			}*/
				mainPathDone = false;
				sidePathIndex = 0;
				mainPathIndex = 0;
				phase = 7;
				break;
			case 55://finalize
				//Gdx.app.log(TAG, "DONEFIFFNIFNIFNFINIFNIFNFINFNIODODODODONDONDONEONDOEOnDONEDOenDONEOEDNEDONEDONENOD");
				for (int x = 0; x < map.width; x++)
					for (int y = 0; y < map.height; y++)
						map.setLocal(x, y, blockAid + r.nextInt(63));

				writeToMap(base, 1024, true);
				for (int x = 0; x < map.width; x++)
					for (int y = 0; y < map.height; y++){
						map.setBGLocal(x, y, blockAid +r .nextInt(63));
					}
				for (int x = 0; x < map.width; x++){
					//Gdx.app.log(TAG, "finalise " + (int) overworld.getHeight((int) (x + map.offset.x)));
					for (int y = skyTop[x]; y < map.height; y++){
						map.setLocal(x, y, 0);
						map.setBGLocal(x, y, 0);
					}
				}
				phase++;
				break;
			case 56://place exit door and the bottom arrival point next to it
                if (hasNextLevel) makeLevelExit(endRoom);
				phase++;
				break;
			case 57://end: top arrival point, with the door back up or out next to it
				finished = true;
				spawns.add(new Spawn(SpawnKind.LEVEL_ENTRANCE, map.width/2+.5f, map.height/2+1.5f, Arrival.TOP, 0));
				makeTopDoor();
				break;
		}
		totalIterations++;
		float progressDelta = (float)base.size / (float)TOTAL_ROOMS_TARGET;
		progress = finished ? 1f : Math.min(progressDelta, .99f);
	}

	private int numberOfTeleports(Array<RoomEntry> main) {
		int total = 0;
		for (RoomEntry r : main){
			for (int i = 0; i < r.teleportOut.length; i++)
				if (r.teleportOut[i]) total++;
		}
		return 100 - total+1;
	}

	private void clear() {
		for (int x = 0; x < map.width; x++)
			for (int y = 0; y < map.height; y++)
				map.setLocal(x, y, 0);
	}

	/** Columns tried next to a door, nearest first, so that an arrival never stands in contact with a door. */
	private static final int[] ARRIVAL_OFFSETS = {2, -2, 3, -3, 4, -4, 5, -5, 6, -6};

	/** The level's way down, plus the bottom arrival point (where a LEVEL_UP door of the level below leads). */
	private void makeLevelExit(RoomEntry entry) {
		GridPoint2 exit = entry.room.exit.first();
		int doorX = entry.offset.x + exit.x, doorRow = entry.offset.y + exit.y;
		spawns.add(new Spawn(SpawnKind.LEVEL_EXIT, doorX + .5f, doorRow + 1, dungeonId, z + 1));
		int x = doorX + ARRIVAL_OFFSETS[0], row = doorRow;
		for (int dx : ARRIVAL_OFFSETS) {
			int standRow = findStandRow(doorX + dx, doorRow + 1, 4);
			if (standRow >= 0) {
				x = doorX + dx;
				row = standRow;
				break;
			}
		}
		spawns.add(new Spawn(SpawnKind.LEVEL_ENTRANCE, x + .5f, row + 1.5f, Arrival.BOTTOM, 0));
	}

	/**
	 * The door out of the level, placed next to the top arrival point: LEVEL_UP below level 0, TO_SURFACE at level 0.
	 * Both sit a couple of tiles from the arrival so arriving does not trigger them.
	 */
	private void makeTopDoor() {
		int entranceX = map.width/2, entranceRow = map.height/2 + 1;
		int x = entranceX + ARRIVAL_OFFSETS[0], row = entranceRow;
		for (int dx : ARRIVAL_OFFSETS) {
			int standRow = findStandRow(entranceX + dx, entranceRow, 6);
			if (standRow >= 0) {
				x = entranceX + dx;
				row = standRow;
				break;
			}
		}
		if (z > 0) spawns.add(new Spawn(SpawnKind.LEVEL_UP, x + .5f, row + 1, dungeonId, z - 1));
		else spawns.add(new Spawn(SpawnKind.TO_SURFACE, x + .5f, row + 1, 0, 0));
	}

	/**
	 * The lowest row {@code y <= startRow} (within {@code maxDrop} rows) where a character can stand in column {@code x}:
	 * a free tile with headroom above a blocked tile. -1 when there is none.
	 */
	private int findStandRow(int x, int startRow, int maxDrop) {
		for (int y = startRow; y >= startRow - maxDrop; y--) {
			if (!blockedAt(x, y) && !blockedAt(x, y + 1) && blockedAt(x, y - 1)) return y;
		}
		return -1;
	}

	private boolean blockedAt(int x, int y) {
		if (x < 0 || y < 0 || x >= map.width || y >= map.height) return true;
		return map.isSolid(map.tiles[y + x * map.width]);
	}

	private int roomDistance(RoomEntry r1, RoomEntry r2) {
		RoomEntry finalR = main.peek();
		tmp.set(r1.offset).add(r1.room.blocks[0].length * (r1.room.flipped?-1:1), r1.room.blocks.length);
		endRoomPoint.set(r2.offset).add(r2.room.blocks[0].length * (r2.room.flipped?-1:1), r2.room.blocks.length);
		//return Math.abs(tmp.x - endRoomPoint.x) + Math.abs(tmp.y - endRoomPoint.y);
		return (int)tmp.dst(endRoomPoint);

	}

	/*private RoomEntry getNextAvailableBaseRoom() {
		for (RoomEntry r : base){
			for (int i = 0; i < r.room.exit.size; i++){
				if (!r.exitsUsed[i] && r.room.exitFilters.get(i).size == 0){
					//Gdx.app.log(TAG, "avail r " + i + r);
					return r;
				}
			}
		}
		if (true) throw new GdxRuntimeException("no available exits");
		return null;
		//return base.peek();
	}*/
	private RoomEntry getNextAvailableBaseRoom() {
		RoomEntry r = base.peek();
		int index = r.getNextUnusedUnFilteredExitIndex();
		if (index == -1) throw new GdxRuntimeException("no exit");
		return r;
	}
	private RoomEntry getNextAvailableRoom() {
		for (RoomEntry room : base){
			int index = room.getNextUnusedExitIndex();
			if (index != -1)
				return room;
		}

		return null;
	}

	private void writeToMap(Array<RoomEntry> list, int i) {
		writeToMap(list, i, false);
	}
	private void writeToMap(Array<RoomEntry> list, int i, boolean finalPass) {
		for (int t = 0; t < list.size; t++){
			RoomEntry r = list.get(t);
			writeToMap(r, i, finalPass);
		}
	}
	private int getDistance(Array<RoomEntry> main, DungeonGenerator.DistanceType distanceType) {
		if (distanceType == DungeonGenerator.DistanceType.START_TO_END_DIST){
			RoomEntry finalR = main.peek();
			RoomEntry firstR = main.get(0);
			int dx = Math.abs(finalR.offset.x - firstR.offset.x);
			int dy = Math.abs(finalR.offset.y - firstR.offset.y);
			return dx * dx + dy * dy;
		} else if (distanceType == DungeonGenerator.DistanceType.TOTAL_AREA){
			RoomEntry firstR = main.get(0);
			int x0 = firstR.offset.x;
			int x1 = firstR.offset.x + firstR.room.blocks[0].length;
			int y0 = firstR.offset.y;
			int y1 = firstR.offset.y + firstR.room.blocks.length;
			for (int i = 1; i < main.size; i++){
				RoomEntry rm = main.get(i);
				x0 = Math.min(x0,  rm.offset.x);
				x1 = Math.max(x1, rm.offset.x + rm.room.blocks[0].length);
				y0 = Math.min(y0, rm.offset.y);
				y1 = Math.max(y1, rm.offset.y + rm.room.blocks.length);
			}
			return (x1 - x0) * (y1 - y0);
		} else if (distanceType == DungeonGenerator.DistanceType.CLOSEST_TO_END_ROOM){
			RoomEntry finalR = main.peek();
			//tmp.set(finalR.offset).add(finalR.room.blocks.length * (finalR.room.flipped?-1:1), finalR.room.blocks[0].length);
			//endRoomPoint.set(endRoom.offset).add(endRoom.room.blocks.length * (endRoom.room.flipped?-1:1), endRoom.room.blocks[0].length);

			return roomDistance(finalR, endRoom);
		}
		return 0;
	}
	GridPoint2 tmp = new GridPoint2(), endRoomPoint = new GridPoint2();
	Array<Room> validRooms = new Array<Room>();
	RoomComparator roomComparator = new RoomComparator();
	private boolean makeRooms(int tries, int maxRooms, boolean finalPass, boolean filters) {
		int count = 0, roomCount = 0, iterationsCount = 0;
		boolean done = false;
		int triesWithoutSuccess = 0;
		while (!done && count < tries && iterationsCount < 500) {

			count++;
			RoomEntry re = new RoomEntry();
			RoomEntry pre = null;
			pre = main.peek();
			//pre = getNextAvailableRoomMain();
			//if (room == null) throw new GdxRuntimeException("hklfsd");
			if (pre == null) throw new GdxRuntimeException("hklfsd" + main.size);
			int exitIndex = 0;
			if (filters) {
				exitIndex = pre.getNextUnusedExitIndex();
			} else {
				exitIndex = pre.getNextUnusedUnFilteredExitIndex();
			}
			if (exitIndex == -1) throw new GdxRuntimeException("no exits left");
			roomComparator.setPre(pre, exitIndex);
			validRooms.clear();
			Room room = null;
			if (filters){
				int ind = 0;
				Room rm = null;
				for (int i = 0; i < NUMBER_OF_ROOMS_TO_COMPARE; i++){
					ind = r.nextInt(rooms.size);
					rm = rooms.get(ind);
					while (rm.exit.size > 1 | !rm.isCompatibleWith(pre, exitIndex)) {
						ind = r.nextInt(rooms.size);
						rm = rooms.get(ind);
					}
					validRooms.add(rm);
				}
				// A stable sort, like libGDX's, so the same room wins. Not Array.sort: its sorter is a shared static.
				Room[] sorted = validRooms.toArray(Room.class);
				java.util.Arrays.sort(sorted, roomComparator);
				room = sorted[sorted.length - 1];
                //Gdx.app.log(TAG, "room filters " + pre.filters);
			} else {
				Room rm = null;
				do {
					int ind = r.nextInt(rooms.size);
					rm = rooms.get(ind);
				} while (!rm.isCompatibleWith(pre, exitIndex));
				room = rm;
			}

			//Gdx.app.log(TAG, "ind " + rooms.size + "  " + room.flipped + "  " + pre.teleportOut[exitIndex]);

			/*if (pre.teleportOut[exitIndex]){
				room = startRooms.get(r.nextInt(startRooms.size-1));
			}*/
			re.room = room;
			//if (r.nextBoolean()) re.teleportOut[re.getNextUnusedExitIndex()] = true;
			GridPoint2 exit = pre.room.exit.get(exitIndex);
			int exDir = Room.getExitBitmask(pre.room, exitIndex);
			//int entDir = Room.getEntranceBitmask(re.room, re.exitIndex);

			boolean found = false;
			boolean teleported = false;

			int entranceIndex = 0;
			int w = re.room.blocks[0].length;
			int h = re.room.blocks.length;
			while (!found && entranceIndex < re.room.entrance.size){

				re.offset.set(pre.offset);
				re.offset.x += exit.x;
				re.offset.y += exit.y;
				re.offset.x -= re.room.entrance.get(entranceIndex).x;
				re.offset.y -= re.room.entrance.get(entranceIndex).y;
				//Gdx.app.log(TAG, "entrance " + re.room.entrance.get(re.entranceIndex) + exit);

				if ((exDir & Room.LEFT) != 0) {
					re.offset.x -= expand ? 2 : 1;
					//w++;
				} else if ((exDir & Room.RIGHT) != 0) {
					re.offset.x += expand ? 2 : 1;
					//w--;
				} else if ((exDir & Room.UP) != 0) {
					re.offset.y += expand ? 2 : 1;
					//h--;
				} else if ((exDir & Room.DOWN) != 0) {
					re.offset.y -= expand ? 2 : 1;
					//h++;
				}
				found = mapIsClear(re.offset.x, re.offset.y, w, h);
				entranceIndex++;
			}

			if (!found && triesWithoutSuccess > tries / 2) {
				re.offset.x += r.nextInt(teleportDiameter) - teleportDiameter / 2;
				re.offset.y += r.nextInt(teleportDiameter) - teleportDiameter / 2;
				if (r.nextBoolean())
					teleportDiameter = Math.min(map.width, teleportDiameter + 1);
				found = mapIsClear(re.offset.x, re.offset.y, w, h);
				teleported = true;
				//Gdx.app.log(TAG, "tried to teleport");
			}
			if (found) {
				triesWithoutSuccess = 0;
				//Gdx.app.log(TAG, "success");
				//if (finalPass && teleported) Gdx.app.log(TAG, "teleported");

				writeToMap(re, 1024);

				re.filters.putAll(pre.filters);
				re.filters.putAll(pre.room.exitFilters.get(exitIndex));
				if (filters) re.stepsFromMainPath = pre.stepsFromMainPath + 1;
				roomCount++;


				//if (main.size > 1 || finalPass)


				if (finalPass || main.size > 1) {
					pre.exitsUsed[exitIndex] = true;
				}
				if (filters){
					if (finalPass){
						pre.teleportOut[exitIndex] = teleported;
					}
					pre.next[exitIndex] = re;

					//if (teleported) Gdx.app.log(TAG, "TELE");

				} else {
					pre.teleportOut[exitIndex] = teleported;
					//Gdx.app.log(TAG, "TELE" +teleported);
					pre.next[exitIndex] = re;
				}



				main.add(re);

			} else {
				triesWithoutSuccess++;
				//if (triesWithoutSuccess > tries/2)
					//pre.teleportOut[exitIndex] = true;gdf
			}
			iterationsCount++;
			if (roomCount >= maxRooms){
				done = true;
			}

		}
		//Gdx.app.log(TAG, "made rooms " + iterationsCount + " " + triesWithoutSuccess + "  " + roomCount);
		return done;
	}

	private boolean mapIsClear(int ax, int ay, int w, int h) {
		//Gdx.app.log(TAG, "clear " + w + " " + h + "  x " + ax + " , " + ay);
		//if (ax < 1 || ay < 1 || ax + w >= map.width-1 || ay + h >= map.height-1) return false;
		if (ax < 1 || ay < 1 || ax + w >= map.width-2 || ay + h >= map.height-TOP_FREE_SPACE-1) return false;
//		for (int x = 0; x < w+2; x++)
//			for (int y = 0; y < h+2; y++){
//				if (map.get(x + ax - 1, y + ay - 1) != 0) return false;
//			}
		for (RoomEntry r : main){
			if (r.overlaps(ax, ay, w, h))
				return false;
		}
		for (RoomEntry r : base){
			if (r.overlaps(ax, ay, w, h))
				return false;
		}

		return true;
	}
	private void writeToMap(RoomEntry entry, int i) {
		writeToMap(entry, i, false);
	}
	private void writeToMap(RoomEntry entry, int i, boolean finalPass) {

		//Gdx.app.log(TAG, "write " + entry.offset + " " + entry.room.blocks[0].length + " , " + entry.room.blocks.length);

		if (!finalPass){

			return;
		}
		for (int x = 0; x < entry.room.blocks[0].length; x++)
			for (int y = 0; y < entry.room.blocks.length; y++){
				//map.setLocal(x+entry.offset.x, y + entry.offset.y, i);
			}


			for (int x = 0; x < entry.room.blocks[0].length; x++)
				for (int y = 0; y < entry.room.blocks.length; y++){
					//map.setBGLocal(x+entry.offset.x, y + entry.offset.y, i);
				}



			for (int x = 0; x < entry.room.exit.size; x++){//exit doors
				if (expand){
					int dx = 0, dy = 0;
					int exitIndex = x;
					//exitIndex = 0;
					int exDir = Room.getExitBitmask(entry.room, exitIndex);
					if ((exDir & Room.LEFT) != 0){
						dx = -1;
					} else if ((exDir & Room.RIGHT) != 0){
						dx = 1;
					}else
					if ((exDir & Room.UP) != 0){
						dy = 1;
					} else if ((exDir & Room.DOWN) != 0){
						dy = -1;
					}

					GridPoint2 exit = entry.room.exit.get(exitIndex);

					if (entry.teleportOut[exitIndex]){
						makeDoor(entry, exitIndex);
					} else {
					}
					if (entry.getNextUnusedUnFilteredExitIndex() != -1){
						messages.add("unused exit" + entry.getNextUnusedUnFilteredExitIndex() +"  " + + entry.room.blocks.length + "," + entry.room.blocks[0].length);
					}
					if (entry.teleportOut[exitIndex]){

					} else {//side door/gap
						int doorX = entry.offset.x + exit.x + dx;
						int doorY = entry.offset.y + exit.y + dy;
						int top = entry.offset.y + dy + entry.room.blocks.length;
						RoomEntry nextRoom = entry.next[exitIndex];
						if (nextRoom != null) top = Math.min(top, nextRoom.offset.y + dy + nextRoom.room.blocks.length);
						int doorH = top - doorY;
						map.setLocal(doorX, doorY, 0);
						map.setLocal(doorX, doorY+1, 0);
						//map.setLocal(entry.offset.x + exit.x + dx, entry.offset.y + exit.y + dy + 1, 0);
//						if (!shouldPreserveWalls(entry)){
						if (!shouldPreserveWalls(doorX, doorY, doorH)){
						    for (int sy = doorY + 1; sy < top; sy++){
                                map.setLocal(doorX, sy, 0);
                            }
                        }
					}

				}

			}

			//write actual room blocks
			for (int x = 0; x < entry.room.blocks[0].length; x++)
				for (int y = 0; y < entry.room.blocks.length; y++){
					int b = entry.room.blocks[entry.room.blocks.length-y-1][entry.room.blocks[0].length-1-x];

					BlockDistributionArray d = entry.room.distributions.get(b);
					//Gdx.app.log(TAG, "dist " + d);

					BlockDistributionArray srcDist = entry.room.distributions.get(b);
					float total = srcDist.getTotalWeight();

					float targetWeight = r.nextFloat() * total;
					total = 0f;
					BlockDistribution result = srcDist.getItemAtWeight(targetWeight);
					boolean done = false;
					int blockID = 0;
					switch (result.value){
						case ENTRANCE:
						case EXIT:
							break;
						case BLOCKA:
							blockID = blockAid + r.nextInt(64);
							break;
						case BLOCKB:
							blockID = blockBid + r.nextInt(64);
							break;
						case SLOPEA:
							blockID = slopeAid + r.nextInt(64);
							break;
						case SLOPEB:
							blockID = slopeBid + r.nextInt(64);
							break;
						case EMPTY:
							blockID = 0;
							break;
						case LADDER:
							blockID = 1024;
							break;

					}

					map.setLocal(x+entry.offset.x, y + entry.offset.y, blockID);
					//map.setLocal(x+entry.offset.x, y + entry.offset.y, i);
					for (BlockDistribution dd : srcDist.val){
						switch (dd.value){
							case SPAWN_SMALL:
                            case SPAWN_MEDIUM:
                            case SPAWN_MINOR_BOSS:
                                spawns.add(new Spawn(SpawnKind.ROOM_MARKER, x + entry.offset.x + .5f, y + entry.offset.y, 0, 0));
								break;
						}
					}
					//special blocks
				}

	}

	private boolean shouldPreserveWalls(int doorX, int doorY, int doorH) {
		//if (entry.room.preserveWalls) return true;
		for (RoomEntry r : base){

			if (r.overlaps(doorX, doorY, doorH) && r.room.preserveWalls){
				//Gdx.app.log(TAG, "Preserve wallds");
				return true;
			}
			//if (r.overlaps(entry) != entry.overlaps(r)) throw new GdxRuntimeException("");
		}


		return false;
	}

	private boolean shouldPreserveWalls(RoomEntry entry) {
		//if (entry.room.preserveWalls) return true;
        for (RoomEntry r : base){

			if (r.overlaps(entry) && r.room.preserveWalls){
            	//Gdx.app.log(TAG, "Preserve wallds");
                return true;
            }
            if (r.overlaps(entry) != entry.overlaps(r)) throw new GdxRuntimeException("");
        }


        return false;
    }

	private void makeDoor(RoomEntry entry, int exitIndex) {
		int exDir = Room.getExitBitmask(entry.room, exitIndex);
		int dx = 0, dy = 0;
		/*if ((exDir & Room.LEFT) != 0){
			dx = -1;
		} else if ((exDir & Room.RIGHT) != 0){
			dx = 1;
		}else
		if ((exDir & Room.UP) != 0){
			dy = 1;
		} else if ((exDir & Room.DOWN) != 0){
			dy = -1;
		}*/

		GridPoint2 exit = entry.room.exit.get(exitIndex);
		GridPoint2 entrance = new GridPoint2();
		RoomEntry nextRoom = entry.next[exitIndex];
		for (int i = 0; i < nextRoom.room.entrance.size; i++){
			GridPoint2 theEntrance = nextRoom.room.entrance.get(i);
			entrance.set(nextRoom.offset).add(theEntrance);
		}

		spawns.add(new Spawn(SpawnKind.DOOR, entry.offset.x + exit.x + dx + .5f, entry.offset.y + exit.y + dy+1, entrance.x, entrance.y));
		spawns.add(new Spawn(SpawnKind.DOOR_ARRIVAL, entrance.x+.5f, entrance.y+1, 0, 0));
		
	}


	private class RoomComparator implements Comparator<Room> {
		private RoomEntry pre;
		private int preExitIndex;

		public void setPre(RoomEntry room, int exitIndex){
			this.pre = room;
			this.preExitIndex = exitIndex;
		}
		@Override
		public int compare(Room r1, Room r2) {
			int c1 = 0, c2 = 0;
			IntMap<Dist> exitF = pre.room.exitFilters.get(preExitIndex);
			IntMap.Entries<Dist> entries = exitF.entries();
			while (entries.hasNext()){
				IntMap.Entry<Dist> entry = entries.next();
				if (r1.entranceFilters.get(0).containsKey(entry.key))
					c1++;
				if (r2.entranceFilters.get(0).containsKey(entry.key))
					c2++;
			}
			entries = pre.filters.entries();
			while (entries.hasNext()){
				IntMap.Entry<Dist> entry = entries.next();
				if (r1.entranceFilters.get(0).containsKey(entry.key))
					c1++;
				if (r2.entranceFilters.get(0).containsKey(entry.key))
					c2++;
			}

			return c1 - c2;
		}
	}

}
