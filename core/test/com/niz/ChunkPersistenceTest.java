package com.niz;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.utils.Array;
import com.niz.app.Main;
import com.niz.app.Simulation;
import com.niz.game.GameEngine;
import com.niz.game.component.Body;
import com.niz.game.component.Door;
import com.niz.game.component.Inventory;
import com.niz.game.component.LevelEntrance;
import com.niz.game.component.Belt;
import com.niz.game.component.Physics;
import com.niz.game.component.Player;
import com.niz.game.component.Position;
import com.niz.game.component.SpriteStatic;
import com.niz.game.entity.EntityRestorer;
import com.niz.game.system.PathfindingUpdateSystem;
import com.niz.game.system.WorkerSystem;
import com.niz.util.SimplexNoise;
import com.niz.world.WorldDefinition;
import com.niz.world.blocks.Blocks;
import com.niz.world.map.Arrival;
import com.niz.world.map.ChunkState;
import com.niz.world.map.Map;
import com.niz.world.map.OverworldSystem;
import com.niz.world.map.Space;
import com.niz.world.mapgen.SurfaceGenerator;
import com.niz.world.persistence.ChunkIO;
import com.niz.world.persistence.EntitySerializationSystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** Chunk files, unloading and reloading, in-place saves, dungeon determinism and arrivals, on a temporary world folder. */
class ChunkPersistenceTest extends HeadlessTest {
    private static final int WORLD_SEED = 4242;
    @TempDir File directory;
    private GameEngine engine;
    private OverworldSystem world;
    private WorkerSystem workers;
    private WorldDefinition definition;
    private FileHandle folder;

    @BeforeEach
    void setUp() {
        folder = Gdx.files.absolute(directory.getAbsolutePath());
        start(folder);
    }

    @AfterEach
    void tearDown() {
        engine.dispose();
    }

    private void start(FileHandle worldFolder) {
        definition = new WorldDefinition();
        definition.set(WORLD_SEED, "test");
        definition.folder = worldFolder;
        engine = Simulation.headless(Gdx.files.local("../android/assets"), definition);
        world = engine.getSystem(OverworldSystem.class);
        world.simplexNoise = new SimplexNoise(definition.seed);
        world.setProcessing(true);
        workers = engine.getSystem(WorkerSystem.class);
        // Needs the jump probes of a started world; chunk streaming does not.
        engine.getSystem(PathfindingUpdateSystem.class).setProcessing(false);
    }

    private void frame() {
        engine.tick++;
        engine.update(Main.timeStep);
        engine.render(Main.timeStep);
    }

    private void pumpUntil(String what, BooleanSupplier done) {
        for (int i = 0; i < 20000; i++) {
            if (done.getAsBoolean()) return;
            frame();
        }
        fail("Timed out waiting for " + what);
    }

    /** Requests the chunk of a single-chunk space and finishes every job, as pausing would. */
    private void settle() {
        frame();
        workers.drainAll();
    }

    private Map attachHandMadeChunk(Space space) {
        world.restoreSpace(space, false, 0, 0);
        Map map = world.obtainChunk();
        map.offset.set(0, 0);
        Random random = new Random(7);
        for (int i = 0; i < map.tiles.length; i++) {
            map.tiles[i] = random.nextInt(4) == 0 ? Blocks.STONE + random.nextInt(64) : 0;
            map.backTiles[i] = random.nextInt(3) == 0 ? Blocks.DIRT + random.nextInt(8) : 0;
        }
        world.onFinishedMap(0, 0, map);
        world.onChunkEntitiesReady(0, 0);
        return map;
    }

    private PooledEntity addDoor(float x, float y, Door.Kind kind, int dungeonId, int level) {
        PooledEntity door = engine.createEntity();
        door.add(Position.class).pos.set(x, y);
        Body body = door.add(Body.class);
        body.width = .5f;
        body.height = 1f;
        // Saving a sprite reads its texture coordinates. Headless has no atlas, so use a plain one.
        door.add(SpriteStatic.class).s = new Sprite();
        Door d = door.add(Door.class);
        d.kind = kind;
        d.dungeonId = dungeonId;
        d.level = level;
        d.endPoint.set(5, 6);
        engine.addEntity(door);
        return door;
    }

    private static boolean sameBlocks(Map a, Map b) {
        return java.util.Arrays.equals(a.tiles, b.tiles) && java.util.Arrays.equals(a.backTiles, b.backTiles);
    }

    @Test
    void chunkFilesLiveInPerSpaceFolders() {
        assertEquals(folder.child("surface").child("c_3_4.map").path(), Space.surface().chunkFile(folder, 3, 4, "map").path());
        assertEquals(folder.child("dungeon_7").child("level_2").child("c_0_0.ent").path(),
                Space.dungeon(7, 2).chunkFile(folder, 0, 0, "ent").path());
        assertThrows(IllegalStateException.class, () -> Space.menu().chunkFile(folder, 0, 0, "map"));
    }

    @Test
    void mapFileHeaderIsValidated() throws Exception {
        Map map = new Map(256, 256);
        FileHandle file = folder.child("c_0_0.map");
        ChunkIO.writeMap(file, map);
        assertTrue(ChunkIO.isValidMapFile(file, 256, 256));
        assertFalse(folder.child("c_0_0.map.tmp").exists(), "the temp file is moved over the real file");
        assertFalse(ChunkIO.isValidMapFile(file, 128, 128), "size mismatch is treated as missing");
        assertFalse(ChunkIO.isValidMapFile(folder.child("missing.map"), 256, 256));
        file.writeBytes(new byte[] {1, 2, 3}, false);
        assertFalse(ChunkIO.isValidMapFile(file, 256, 256), "garbage is treated as missing");
    }

    @Test
    void loadingAMapMarksEverythingDirty() throws Exception {
        Map source = new Map(256, 256);
        source.tiles[100] = Blocks.STONE;
        FileHandle file = folder.child("c_0_0.map");
        ChunkIO.writeMap(file, source);
        Map target = new Map(256, 256);
        java.util.Arrays.fill(target.dirty, false);
        java.util.Arrays.fill(target.physicsDirty, false);
        target.dirtyPath.clear();
        ChunkIO.readMap(file, target);
        assertEquals(Blocks.STONE, target.tiles[100]);
        for (boolean dirty : target.dirty) assertTrue(dirty);
        for (boolean dirty : target.physicsDirty) assertTrue(dirty);
        assertTrue(target.dirtyPath.nextClearBit(0) >= 256 * 256, "every tile needs its path rebuilt");
    }

    @Test
    void travelAwayAndBackRestoresTilesAndEntities() throws Exception {
        Map map = attachHandMadeChunk(Space.dungeon(5, 0));
        map.set(10, 10, Blocks.STONE + 5);
        map.setBG(11, 12, Blocks.DIRT + 3);
        PooledEntity door = addDoor(40.5f, 60f, Door.Kind.LEVEL_DOWN, 5, 1);
        long doorId = door.getId();
        int[] tiles = map.tiles.clone(), backTiles = map.backTiles.clone();

        // The level below exists on disk already (no entities file at all).
        Map below = new Map(256, 256);
        for (int i = 0; i < below.tiles.length; i++) below.tiles[i] = Blocks.STONE;
        ChunkIO.writeMap(Space.dungeon(5, 1).chunkFile(folder, 0, 0, "map"), below);

        world.travel(Space.dungeon(5, 1), Arrival.index(0));
        pumpUntil("the level below", () -> world.chunkState(0, 0) == ChunkState.LOADED && world.isChunkReady(0, 0)
                && world.space().level == 1);
        assertTrue(Space.dungeon(5, 0).chunkFile(folder, 0, 0, "map").exists(), "the old level's map was saved");
        assertTrue(Space.dungeon(5, 0).chunkFile(folder, 0, 0, "ent").exists(), "and its entities");
        assertNull(engine.getEntity(doorId), "the door left the engine with its chunk");
        assertArrayEquals(below.tiles, world.getMapFor(0, 0).tiles);
        assertEquals(0, engine.getEntitiesFor(Family.all(Door.class).get()).size());

        world.travel(Space.dungeon(5, 0), Arrival.index(0));
        pumpUntil("the level above", () -> world.chunkState(0, 0) == ChunkState.LOADED && world.isChunkReady(0, 0)
                && world.space().level == 0);
        Map reloaded = world.getMapFor(0, 0);
        assertArrayEquals(tiles, reloaded.tiles);
        assertArrayEquals(backTiles, reloaded.backTiles);
        Entity restored = engine.getEntity(doorId);
        assertNotNull(restored, "the door is back with its old id");
        Door data = restored.getComponent(Door.class);
        assertEquals(Door.Kind.LEVEL_DOWN, data.kind);
        assertEquals(5, data.dungeonId);
        assertEquals(1, data.level);
        assertEquals(5, data.endPoint.x);
        assertEquals(6, data.endPoint.y);
        assertEquals(40.5f, restored.getComponent(Position.class).pos.x);
        assertEquals(60f, restored.getComponent(Position.class).pos.y);
        assertEquals(.5f, restored.getComponent(Body.class).width);
        for (boolean dirty : reloaded.dirty) assertTrue(dirty, "a loaded chunk is redrawn in full");
    }

    @Test
    void savingInPlaceKeepsChunksAndEntitiesLive() throws Exception {
        Map map = attachHandMadeChunk(Space.dungeon(6, 0));
        PooledEntity door = addDoor(30.5f, 20f, Door.Kind.LEVEL_UP, 6, 0);
        long doorId = door.getId();

        workers.drainAll();
        assertEquals(1, world.saveLoadedChunks());

        FileHandle mapFile = Space.dungeon(6, 0).chunkFile(folder, 0, 0, "map");
        assertTrue(mapFile.exists());
        assertTrue(Space.dungeon(6, 0).chunkFile(folder, 0, 0, "ent").exists());
        assertEquals(ChunkState.LOADED, world.chunkState(0, 0));
        assertSame(map, world.getMapFor(0, 0));
        assertSame(door, engine.getEntity(doorId), "entities are written, not detached");
        assertEquals(Door.Kind.LEVEL_UP, door.getComponent(Door.class).kind);

        Map onDisk = new Map(256, 256);
        ChunkIO.readMap(mapFile, onDisk);
        assertTrue(sameBlocks(map, onDisk));
        Array<PooledEntity> restored = new Array<>();
        ChunkIO.readEntities(Space.dungeon(6, 0).chunkFile(folder, 0, 0, "ent"), engine, restored);
        assertEquals(1, restored.size);
        assertEquals(doorId, restored.first().getId());
        assertEquals(Door.Kind.LEVEL_UP, restored.first().getComponent(Door.class).kind);

        // Saving twice is fine, and a later edit is picked up.
        map.set(3, 3, Blocks.STONE + 9);
        assertEquals(1, world.saveLoadedChunks());
        ChunkIO.readMap(mapFile, onDisk);
        assertEquals(Blocks.STONE + 9, onDisk.tiles[3 + 3 * 256]);
        assertEquals(ChunkState.LOADED, world.chunkState(0, 0));
    }

    @Test
    void playersAreNotSavedWithTheirChunk() throws Exception {
        attachHandMadeChunk(Space.dungeon(6, 0));
        PooledEntity player = engine.createEntity();
        player.add(Player.class);
        player.add(Position.class).pos.set(20.5f, 20f);
        engine.addEntity(player);
        addDoor(30.5f, 20f, Door.Kind.TELEPORT, 0, 0);
        assertEquals(1, world.saveLoadedChunks());
        Array<PooledEntity> restored = new Array<>();
        ChunkIO.readEntities(Space.dungeon(6, 0).chunkFile(folder, 0, 0, "ent"), engine, restored);
        assertEquals(1, restored.size);
        assertNotNull(restored.first().getComponent(Door.class));
    }

    @Test
    void locationRoundTripsThroughPlayerFile() {
        world.restoreSpace(Space.dungeon(7, 2), true, 12.5f, 99f);
        PooledEntity player = engine.createEntity();
        player.add(Belt.class);
        player.add(Player.class);
        player.add(Position.class).pos.set(3.5f, 4.5f);
        player.add(Inventory.class);
        engine.addEntity(player);
        engine.getSystem(EntitySerializationSystem.class).saveAllNow(folder);
        engine.dispose();

        start(folder);
        Array<PooledEntity> players = new Array<>();
        engine.getSystem(EntitySerializationSystem.class).loadGame(folder, players);
        assertEquals(1, players.size);
        assertTrue(world.space().sameAs(Space.dungeon(7, 2)));
        assertTrue(world.hasSurfaceReturn());
        assertEquals(12.5f, world.surfaceReturnX());
        assertEquals(99f, world.surfaceReturnY());
        assertEquals(2, world.currentZ);

        for (PooledEntity restored : players) EntityRestorer.publish(engine, restored);
        world.restoreSpace(Space.surface(), false, 0, 0);
        engine.getSystem(EntitySerializationSystem.class).saveAllNow(folder);
        engine.dispose();
        start(folder);
        engine.getSystem(EntitySerializationSystem.class).loadGame(folder, players);
        assertEquals(Space.Kind.SURFACE, world.space().kind);
        assertFalse(world.hasSurfaceReturn());
    }

    private List<String> generate(int dungeonId, int level, int[][] tilesOut) {
        world.restoreSpace(Space.dungeon(dungeonId, level), false, 0, 0);
        settle();
        assertTrue(world.isChunkReady(0, 0), "generation finished");
        tilesOut[0] = world.getMapFor(0, 0).tiles.clone();
        List<String> spawned = new ArrayList<>();
        for (Entity e : engine.getEntities()) {
            Position p = e.getComponent(Position.class);
            if (p == null) continue;
            Door door = e.getComponent(Door.class);
            LevelEntrance entrance = e.getComponent(LevelEntrance.class);
            spawned.add(p.pos + " " + (door == null ? "-" : door.kind + "/" + door.dungeonId + "/" + door.level)
                    + " " + (entrance == null ? "-" : "entrance" + entrance.index)
                    + " " + e.getComponents().size());
        }
        Collections.sort(spawned);
        return spawned;
    }

    @Test
    void dungeonLevelsAreDeterministicPerDungeonId() {
        int[][] a = new int[1][], b = new int[1][], other = new int[1][];
        List<String> first = generate(3, 0, a);
        engine.dispose();
        start(Gdx.files.absolute(new File(directory, "second").getAbsolutePath()));
        List<String> second = generate(3, 0, b);
        assertArrayEquals(a[0], b[0], "same world seed, dungeon and level: identical tiles");
        assertEquals(first, second, "and identical doors, arrivals and spawn markers");
        assertFalse(first.isEmpty());

        engine.dispose();
        start(Gdx.files.absolute(new File(directory, "third").getAbsolutePath()));
        generate(4, 0, other);
        assertFalse(java.util.Arrays.equals(a[0], other[0]), "a different dungeon id gives a different layout");
    }

    @Test
    void generatedLevelsHaveArrivalsAndDoorsApart() {
        int levels = engine.getSystem(com.niz.game.system.RoomCatalogSystem.class).dungeonLevels();
        assertTrue(levels >= 2);
        for (int level = 0; level < levels; level++) {
            engine.dispose();
            start(Gdx.files.absolute(new File(directory, "level" + level).getAbsolutePath()));
            generate(9, level, new int[1][]);
            Entity top = null, bottom = null, up = null, down = null;
            for (Entity e : engine.getEntities()) {
                LevelEntrance entrance = e.getComponent(LevelEntrance.class);
                if (entrance != null && entrance.index == 0) top = e;
                if (entrance != null && entrance.index == 1) bottom = e;
                Door door = e.getComponent(Door.class);
                if (door == null) continue;
                if (door.kind == Door.Kind.LEVEL_DOWN) down = e;
                if (door.kind == Door.Kind.LEVEL_UP || door.kind == Door.Kind.TO_SURFACE) up = e;
                if (door.kind == Door.Kind.LEVEL_DOWN) {
                    assertEquals(9, door.dungeonId);
                    assertEquals(level + 1, door.level);
                }
                if (door.kind == Door.Kind.LEVEL_UP) {
                    assertTrue(level > 0, "LEVEL_UP only below level 0");
                    assertEquals(level - 1, door.level);
                }
                if (door.kind == Door.Kind.TO_SURFACE) assertEquals(0, level, "TO_SURFACE only at level 0");
            }
            assertNotNull(top, "top arrival, level " + level);
            assertNotNull(up, level == 0 ? "TO_SURFACE door" : "LEVEL_UP door");
            assertEquals(level == 0 ? Door.Kind.TO_SURFACE : Door.Kind.LEVEL_UP, up.getComponent(Door.class).kind);
            assertTrue(Math.abs(pos(top).x - pos(up).x) >= 1.5f, "the top arrival is clear of its door");
            if (level + 1 < levels) {
                assertNotNull(down, "LEVEL_DOWN door, level " + level);
                assertNotNull(bottom, "bottom arrival, level " + level);
                assertTrue(Math.abs(pos(bottom).x - pos(down).x) >= 1.5f, "the bottom arrival is clear of the way down");
            } else {
                assertNull(down, "the last level has no way down, level " + level);
                assertNull(bottom, "and so no bottom arrival, level " + level);
            }
        }
    }

    @Test
    void dungeonDepthIsTheLevelsWithAllFourRoomSets() {
        // The assets have easy and med rooms of every kind, but nothing tagged hard, hardstart or hardend.
        assertEquals(2, engine.getSystem(com.niz.game.system.RoomCatalogSystem.class).dungeonLevels());
    }

    private static com.badlogic.gdx.math.Vector2 pos(Entity e) {
        return e.getComponent(Position.class).pos;
    }

    @Test
    void playerIsPlacedAtTheRequestedArrival() {
        world.restoreSpace(Space.dungeon(9, 0), false, 0, 0);
        PooledEntity player = engine.createEntity();
        player.add(Player.class);
        player.add(Position.class).pos.set(500, 500);
        player.add(Physics.class);
        engine.addEntity(player);

        world.travel(Space.dungeon(9, 0), Arrival.index(1));
        pumpUntil("placement", () -> player.getComponent(com.niz.game.component.PlaceAtStartPoint.class) == null);
        Entity bottom = null;
        for (Entity e : engine.getEntities()) {
            LevelEntrance entrance = e.getComponent(LevelEntrance.class);
            if (entrance != null && entrance.index == 1) bottom = e;
        }
        assertNotNull(bottom);
        assertEquals(pos(bottom).x, player.getComponent(Position.class).pos.x, .01f);
        assertEquals(pos(bottom).y, player.getComponent(Position.class).pos.y, .1f);
        assertTrue(world.isChunkReady(0, 0), "placed only once the chunk was ready");
        assertNull(player.getComponent(com.niz.game.component.OnDoor.class));
    }

    private PooledEntity addPlayer(float x, float y) {
        PooledEntity player = engine.createEntity();
        player.add(Player.class);
        player.add(Position.class).pos.set(x, y);
        player.add(Physics.class);
        engine.addEntity(player);
        return player;
    }

    private static boolean placed(Entity player) {
        return player.getComponent(com.niz.game.component.PlaceAtStartPoint.class) == null;
    }

    /** Saving a sprite reads its texture coordinates, and headless has no atlas: give every static sprite a plain one. */
    private void plainSprites() {
        for (Entity e : engine.getEntitiesFor(Family.all(SpriteStatic.class).get())) {
            SpriteStatic sprite = e.getComponent(SpriteStatic.class);
            if (sprite.s == null) sprite.s = new Sprite();
        }
    }

    private List<Entity> doorsOfKind(Door.Kind kind) {
        List<Entity> found = new ArrayList<>();
        for (Entity e : engine.getEntitiesFor(Family.all(Door.class).get())) {
            if (e.getComponent(Door.class).kind == kind) found.add(e);
        }
        return found;
    }

    /** The spawn column's entrance. Other columns' chunks may be in already: the stall guard loads the 3x3 first. */
    private List<Entity> spawnEntrances() {
        List<Entity> found = new ArrayList<>();
        for (Entity e : doorsOfKind(Door.Kind.ENTER_DUNGEON)) {
            if (e.getComponent(Door.class).dungeonId == SurfaceGenerator.spawnColumn()) found.add(e);
        }
        return found;
    }

    @Test
    void surfaceHeightIsOneFunctionForTheGeneratorAndTheWorld() {
        world.restoreSpace(Space.surface(), false, 0, 0);
        SurfaceGenerator generator = world.surfaceGenerator();
        for (int x = 0; x < Space.SURFACE_CHUNKS_X * Space.SURFACE_CHUNK_SIZE; x += 7) {
            assertEquals((int) world.getHeight(x, 0, 1f), generator.naturalTop(x), "x=" + x);
        }
        // Layer 0 and the far parallax layers read the same function.
        assertEquals(SurfaceGenerator.height(world.simplexNoise, 500, 3, .4f), world.getHeight(500, 3, .4f), 0f);
        assertTrue(world.getHeight(4000, 0, 1f) > 600 && world.getHeight(4000, 0, 1f) < 1000);
        // The dungeon keeps its own formula.
        world.restoreSpace(Space.dungeon(1, 0), false, 0, 0);
        assertTrue(world.getHeight(100, 0, 1f) < 400);
    }

    @Test
    void newGameStartsOnTheSurfaceNextToTheSpawnColumnsEntrance() {
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        pumpUntil("placement on the surface", () -> placed(player));
        assertEquals(Space.Kind.SURFACE, world.space().kind);
        com.badlogic.gdx.math.Vector2 spawn = world.surfaceSpawn(new com.badlogic.gdx.math.Vector2());
        assertEquals(spawn.x, pos(player).x, .01f);
        assertEquals(spawn.y, pos(player).y, .1f);
        assertEquals(world.surfaceGenerator().naturalTop((int) spawn.x) + 2, spawn.y, 0f);
        assertNotEquals(0, world.getBlock((int) spawn.x, (int) spawn.y - 2) & Map.ID_MASK, "terrain under the spawn");
        assertEquals(0, world.getBlock((int) spawn.x, (int) spawn.y) & Map.ID_MASK, "air at the spawn");

        List<Entity> entrances = spawnEntrances();
        assertEquals(1, entrances.size(), "the spawn chunk carries the spawn column's entrance");
        Door door = entrances.get(0).getComponent(Door.class);
        assertEquals(SurfaceGenerator.spawnColumn(), door.dungeonId);
        assertEquals(0, door.level);
        assertTrue(Math.abs(pos(entrances.get(0)).x - pos(player).x) >= 2f, "not placed on the door");
        assertTrue(Math.abs(pos(entrances.get(0)).x - pos(player).x) <= 12f, "but a few tiles from it");
    }

    @Test
    void entranceDoorIsCreatedOnceAndPersistsWithItsChunk() {
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        pumpUntil("surface", () -> placed(player));
        List<Entity> entrances = spawnEntrances();
        assertEquals(1, entrances.size());
        long doorId = entrances.get(0).getId();

        plainSprites();
        world.travel(Space.dungeon(SurfaceGenerator.spawnColumn(), 0), Arrival.index(Arrival.TOP));
        pumpUntil("dungeon", () -> placed(player) && world.space().kind == Space.Kind.DUNGEON);
        assertEquals(0, doorsOfKind(Door.Kind.ENTER_DUNGEON).size(), "the surface chunk and its door left with the surface");
        assertEquals(1, doorsOfKind(Door.Kind.TO_SURFACE).size());

        plainSprites();
        world.travel(Space.surface(), world.surfaceReturnArrival());
        pumpUntil("back on the surface", () -> placed(player) && world.space().kind == Space.Kind.SURFACE);
        entrances = spawnEntrances();
        assertEquals(1, entrances.size(), "loaded from the chunk's entity file, not generated again");
        assertEquals(doorId, entrances.get(0).getId());
    }

    @Test
    void travelWhileSurfaceChunkJobsArePendingNeverAttachesThemToTheNewSpace() {
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        for (int i = 0; i < 6; i++) frame();
        int pending = 0, attached = world.size();
        for (int cx = 30; cx <= 34; cx++) {
            for (int cy = 6; cy <= 7; cy++) if (world.chunkState(cx, cy) == ChunkState.GENERATING) pending++;
        }
        assertTrue(pending > 0, "some chunk jobs of the old space are still queued");
        assertTrue(attached > 0, "and some already ran");

        world.travel(Space.dungeon(9, 0), Arrival.index(Arrival.TOP));
        pumpUntil("placement in the dungeon", () -> placed(player));
        workers.drainAll();
        frame();
        assertEquals(Space.Kind.DUNGEON, world.space().kind);
        assertEquals(1, world.size(), "only the dungeon's chunk is loaded");
        assertEquals(256, world.getMapFor(0, 0).width);
        ImmutableArray<Entity> mapEntities = engine.getEntitiesFor(Family.all(Map.class).get());
        assertEquals(1, mapEntities.size(), "no surface chunk was attached to the engine");
        assertEquals(0, doorsOfKind(Door.Kind.ENTER_DUNGEON).size());
        assertEquals(ChunkState.LOADED, world.chunkState(0, 0));
        // Nothing of the surface was queued for the old chunks: every surface file on disk is a saved, attached chunk.
        FileHandle surface = folder.child("surface");
        assertTrue(surface.exists());
        int maps = 0;
        for (FileHandle f : surface.list()) if (f.extension().equals("map")) maps++;
        assertEquals(attached, maps, "attached chunks were saved, pending ones were dropped");
        assertEquals(1, doorsOfKind(Door.Kind.TO_SURFACE).size());
    }

    @Test
    void travelWhileADungeonLevelIsBeingGeneratedDropsItAndWhatItSpawned() {
        PooledEntity player = addPlayer(10, 10);
        world.travel(Space.dungeon(3, 0), Arrival.index(Arrival.TOP));
        // The job is submitted (and the chunk requested), but synchronous mode runs it on the next update.
        frame();
        assertEquals(ChunkState.GENERATING, world.chunkState(0, 0), "the level is still being built");
        assertEquals(1, workers.pendingJobs());

        world.travel(Space.dungeon(4, 0), Arrival.index(Arrival.TOP));
        pumpUntil("the other dungeon", () -> placed(player) && world.isChunkReady(0, 0));
        workers.drainAll();
        assertEquals(1, world.size());
        assertEquals(ChunkState.LOADED, world.chunkState(0, 0));
        assertEquals(1, engine.getEntitiesFor(Family.all(Map.class).get()).size());
        for (Entity door : doorsOfKind(Door.Kind.LEVEL_DOWN)) assertEquals(4, door.getComponent(Door.class).dungeonId);
        assertEquals(1, doorsOfKind(Door.Kind.TO_SURFACE).size(), "one level's doors, not two");
        int top = 0, bottom = 0;
        for (Entity e : engine.getEntitiesFor(Family.all(LevelEntrance.class).get())) {
            if (e.getComponent(LevelEntrance.class).index == 0) top++; else bottom++;
        }
        assertEquals(1, top);
        assertEquals(1, bottom);
        // The abandoned level wrote nothing, the one in use saves normally.
        assertFalse(Space.dungeon(3, 0).chunkFile(folder, 0, 0, "map").exists());
    }

    @Test
    void skyLightFadesWithCoverAndNeedsNoSkyInADungeon() {
        world.restoreSpace(Space.surface(), false, 0, 0);
        assertTrue(world.hasSky());
        // The top chunk row: the world's top edge is open sky, whatever is loaded above.
        Map top = world.obtainChunk();
        top.offset.set(0, 7 * 128);
        world.onFinishedMap(0, 7, top);
        world.onChunkEntitiesReady(0, 7);
        assertEquals(OverworldSystem.SKY_LEVELS, world.skyLevel(null, 5, 1023), "open sky right above");
        // A column of ground (front blocks, back wall) 12 tiles thick (rows 900..911) with open air over it.
        for (int y = 900; y < 912; y++) {
            top.set(10, y, Blocks.STONE);
            top.setBG(10, y, Blocks.STONE);
        }
        assertEquals(OverworldSystem.SKY_LEVELS, world.skyLevel(top, 10, 911), "the surface tile sees the sky");
        int previous = OverworldSystem.SKY_LEVELS;
        for (int y = 910; y >= 904; y--) {
            int level = world.skyLevel(top, 10, y);
            assertTrue(level < previous && level > 0, "light fades under each covering tile: " + level);
            previous = level;
        }
        assertEquals(0, world.skyLevel(top, 10, 903), "under the sky reach there is none");
        // A back wall alone covers too: the cave behind the surface is not open to the sky.
        top.setBG(12, 906, Blocks.STONE);
        assertTrue(world.skyLevel(top, 12, 905) < OverworldSystem.SKY_LEVELS);
        // A chunk that is not loaded counts as covered.
        assertEquals(0, world.skyLevel(null, 1000, 700));

        world.restoreSpace(Space.dungeon(1, 0), false, 0, 0);
        assertFalse(world.hasSky(), "dungeons are not lit from above");
    }

    @Test
    void surfaceArrivalWaitsForItsChunkAndStreamsAroundTheTarget() {
        PooledEntity player = engine.createEntity();
        player.add(Player.class);
        player.add(Position.class).pos.set(10, 10);
        player.add(Physics.class);
        engine.addEntity(player);

        float tx = 4160.5f, ty = 900f;
        world.travel(Space.surface(), Arrival.at(tx, ty));
        assertNotNull(player.getComponent(com.niz.game.component.PlaceAtStartPoint.class));
        pumpUntil("placement", () -> player.getComponent(com.niz.game.component.PlaceAtStartPoint.class) == null);
        assertEquals(tx, player.getComponent(Position.class).pos.x, .01f);
        assertEquals(ty, player.getComponent(Position.class).pos.y, .1f);
        assertTrue(world.isChunkReadyAt(tx, ty));
        assertTrue(world.size() > 0);
        // Streaming follows the target: nothing loaded farther than the radius from it.
        pumpUntil("streaming", () -> world.size() == (2 * OverworldSystem.LOAD_RADIUS_X + 1) * 2);
        assertEquals(Blocks.STONE >> 9, (world.getBlock(4160, 1) & Map.ID_MASK) >> Map.ID_BITS, "bedrock");
        assertEquals(0, world.getBlock(4160, 1000));
        assertEquals(Blocks.STONE, world.getBlock(0, 100), "an unloaded chunk reads as the space's outside block");
    }
}
