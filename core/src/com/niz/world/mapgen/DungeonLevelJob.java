package com.niz.world.mapgen;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.utils.Array;
import com.niz.game.component.RoomDefinition;
import com.niz.game.entity.EntityFactory;
import com.niz.game.system.RoomCatalogSystem;
import com.niz.game.system.SpawnSystem;
import com.niz.world.WorldDefinition;
import com.niz.world.map.ChunkBuildJob;
import com.niz.world.map.ChunkTicket;
import com.niz.world.map.Map;
import com.niz.world.map.MapSystem;
import com.niz.world.map.OverworldSystem;
import com.niz.world.room.Room;

/**
 * Generates one dungeon level: the room layout and the spawn markers, by a {@link DungeonGenerator}.
 * <ul>
 * <li>{@link #prepare} (main thread) does everything that reads shared state: the room catalog lookups (they register
 *     tag hashes in {@code Data}'s static string table), the level count, and the terrain height of every column of the
 *     active space.</li>
 * <li>{@link #compute} (world-job thread) runs the generator.</li>
 * <li>{@link #commit} (main thread) attaches the map and creates every entity the generator asked for, in order, plus the
 *     room editor's definition entity.</li>
 * </ul>
 */
public final class DungeonLevelJob extends ChunkBuildJob {
	private static final String TAG = "dungeon level job";

	private final WorldDefinition definition;
	private final int dungeonId, z;
	private DungeonGenerator generator;

	public DungeonLevelJob(OverworldSystem world, EngineNiz engine, ChunkTicket ticket, WorldDefinition definition,
			int dungeonId, int z) {
		super(world, engine, ticket);
		this.definition = definition;
		this.dungeonId = dungeonId;
		this.z = z;
	}

	@Override
	public void prepare() {
		RoomCatalogSystem catalog = engine.getSystem(RoomCatalogSystem.class);
		Array<Room> small = catalog.getRoomsForTags(new Array<Room>(), definition.smallRooms[z]);
		Array<Room> big = catalog.getRoomsForTags(new Array<Room>(), definition.bigRooms[z]);
		Array<Room> start = catalog.getRoomsForTags(new Array<Room>(), definition.startRooms[z]);
		Array<Room> end = catalog.getRoomsForTags(new Array<Room>(), definition.endRooms[z]);
		Map map = ticket.map;
		int[] skyTop = new int[map.width];
		for (int x = 0; x < map.width; x++) skyTop[x] = (int) world.getHeight((int) (x + map.offset.x)) + 1;
		generator = new DungeonGenerator(map, definition.seed, dungeonId, z, small, big, start, end,
				z + 1 < catalog.dungeonLevels(), MapSystem.defs, skyTop);
	}

	@Override
	public float progress() {
		return generator == null ? 0f : generator.progress();
	}

	@Override
	public void compute() {
		if (ticket.cancelled) return;
		generator.generate();
	}

	@Override
	public void commit() {
		if (!world.onFinishedMap(ticket)) {
			generator = null;
			return;
		}
		for (String message : generator.messages()) Gdx.app.log(TAG, message);
		for (DungeonGenerator.Spawn spawn : generator.spawns()) execute(spawn);
		// The markers are valid from the start: the spawn system consumes them.
		SpawnSystem spawnSystem = engine.getSystem(SpawnSystem.class);
		if (spawnSystem != null) spawnSystem.markAllValid();
		if (definition.isRoomEditor) {
			EntityFactory.spawnRoomDefinition(engine, definition.folder.child(RoomDefinition.FILE_NAME),
					ticket.map.width / 2);
		}
		generator = null;
		world.onChunkEntitiesReady(ticket);
	}

	private void execute(DungeonGenerator.Spawn spawn) {
		switch (spawn.kind) {
		case ROOM_MARKER:
			EntityFactory.spawnRoomMarker(engine, spawn.x, spawn.y);
			break;
		case DOOR:
			EntityFactory.spawnDoor(engine, spawn.x, spawn.y, new GridPoint2(spawn.a, spawn.b));
			break;
		case DOOR_ARRIVAL:
			EntityFactory.spawnDoorArrival(engine, spawn.x, spawn.y);
			break;
		case LEVEL_EXIT:
			EntityFactory.spawnLevelExit(engine, spawn.x, spawn.y, spawn.a, spawn.b);
			break;
		case LEVEL_ENTRANCE:
			EntityFactory.spawnLevelEntrance(engine, spawn.x, spawn.y, spawn.a);
			break;
		case LEVEL_UP:
			EntityFactory.spawnLevelUp(engine, spawn.x, spawn.y, spawn.a, spawn.b);
			break;
		case TO_SURFACE:
			EntityFactory.spawnToSurface(engine, spawn.x, spawn.y);
			break;
		case SPAWN_MARKER:
			EntityFactory.spawnSpawnMarker(engine, spawn.x, spawn.y, spawn.a);
			break;
		}
	}
}
