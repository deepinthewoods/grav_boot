package com.niz;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.niz.app.Main;
import com.niz.app.Simulation;
import com.niz.game.GameEngine;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.impl.AItemOnGround;
import com.niz.game.action.impl.AProjectile;
import com.niz.game.component.Body;
import com.niz.game.component.Door;
import com.niz.game.component.LevelEntrance;
import com.niz.game.component.MonsterSpawn;
import com.niz.game.component.Physics;
import com.niz.game.component.PickUp;
import com.niz.game.component.Player;
import com.niz.game.component.PlaceAtStartPoint;
import com.niz.game.component.Position;
import com.niz.game.component.SpriteAnimation;
import com.niz.game.component.SpriteStatic;
import com.niz.game.item.Item;
import com.niz.game.system.PathfindingUpdateSystem;
import com.niz.game.system.RandomMapUpdateSystem;
import com.niz.game.system.WorkerSystem;
import com.niz.util.SimplexNoise;
import com.niz.world.WorldDefinition;
import com.niz.world.WorldJob;
import com.niz.world.blocks.Blocks;
import com.niz.world.map.Arrival;
import com.niz.world.map.ChunkState;
import com.niz.world.map.Map;
import com.niz.world.map.OverworldSystem;
import com.niz.world.map.Space;
import com.niz.world.mapgen.SurfaceGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * World jobs: the dungeon generator against the output of the implementation it replaced, threaded against synchronous
 * mode, and the ordering guarantees of the pipeline (save before reload, cancelled jobs, failures).
 */
class WorldJobsTest extends HeadlessTest {
    @TempDir File directory;
    private GameEngine engine;
    private OverworldSystem world;
    private WorkerSystem workers;
    private WorldDefinition definition;
    private FileHandle folder;
    private boolean threaded;

    @AfterEach
    void tearDown() {
        if (engine != null) engine.dispose();
    }

    private void start(String name, int seed, boolean threadedJobs) {
        if (engine != null) engine.dispose();
        threaded = threadedJobs;
        folder = Gdx.files.absolute(new File(directory, name).getAbsolutePath());
        definition = new WorldDefinition();
        definition.set(seed, "test");
        definition.folder = folder;
        engine = Simulation.headless(Gdx.files.local("../android/assets"), definition, threadedJobs);
        world = engine.getSystem(OverworldSystem.class);
        world.simplexNoise = new SimplexNoise(definition.seed);
        world.setProcessing(true);
        workers = engine.getSystem(WorkerSystem.class);
        assertEquals(threadedJobs, workers.isThreaded());
        engine.getSystem(PathfindingUpdateSystem.class).setProcessing(false);
        // Random block updates depend on how many ticks ran, and threaded and synchronous runs pump different numbers.
        engine.getSystem(RandomMapUpdateSystem.class).setProcessing(false);
    }

    private void frame() {
        engine.tick++;
        engine.update(Main.timeStep);
        engine.render(Main.timeStep);
    }

    private void pumpUntil(String what, BooleanSupplier done) {
        long deadline = System.nanoTime() + 8_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (done.getAsBoolean()) return;
            frame();
            if (threaded) Thread.yield();
        }
        fail("Timed out waiting for " + what + " (pending jobs " + workers.pendingJobs() + ", tracked " + world.trackedChunks() + ", loaded " + world.size() + ")");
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
        return player.getComponent(PlaceAtStartPoint.class) == null;
    }

    /** Saving a sprite reads its texture coordinates, and headless has no atlas: give every static sprite a plain one. */
    private void plainSprites() {
        for (Entity e : engine.getEntitiesFor(Family.all(SpriteStatic.class).get())) {
            SpriteStatic sprite = e.getComponent(SpriteStatic.class);
            if (sprite.s == null) sprite.s = new Sprite();
        }
    }

    // ---- the dungeon generator: identical output to the AAgentBuildMap + AGenerateEntities it replaced -----------------

    /** {worldSeed, dungeonId, level, tiles hash, backTiles hash, spawn count, spawn list hash}, from the old generator. */
    private static final long[][] OLD_GENERATOR_OUTPUT = {
            {4242, 3, 0, -1096562863L, 1087769899L, 73, -639918997L},
            {4242, 3, 1, 1686907727L, -751493091L, 37, -1744337358L},
            {4242, 9, 0, 1435573566L, 1436823717L, 67, -974597835L},
            {4242, 9, 1, -234103141L, -45994851L, 33, -225698621L},
            {1, 0, 0, -1290521287L, 147861267L, 77, 316900454L},
            {777, 5, 1, -779451625L, 1649695944L, 33, 1823613993L},
            {123456789, 31, 0, 599103179L, -1604329689L, 55, 774688891L},
    };

    /** Every entity with a position, as a sorted list of descriptions: what a generated level spawned. */
    private List<String> spawnedEntities() {
        List<String> spawned = new ArrayList<>();
        for (Entity e : engine.getEntities()) {
            Position p = e.getComponent(Position.class);
            if (p == null) continue;
            Door door = e.getComponent(Door.class);
            LevelEntrance entrance = e.getComponent(LevelEntrance.class);
            MonsterSpawn spawn = e.getComponent(MonsterSpawn.class);
            spawned.add(p.pos + " " + (door == null ? "-" : door.kind + "/" + door.dungeonId + "/" + door.level + "/" + door.endPoint)
                    + " " + (entrance == null ? "-" : "entrance" + entrance.index)
                    + " " + (spawn == null ? "-" : "spawn" + spawn.z)
                    + " " + e.getComponents().size());
        }
        Collections.sort(spawned);
        return spawned;
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void dungeonGeneratorMatchesTheOldImplementationExactly(boolean threadedJobs) {
        for (long[] expected : OLD_GENERATOR_OUTPUT) {
            String label = expected[0] + "," + expected[1] + "," + expected[2];
            start("old_" + label, (int) expected[0], threadedJobs);
            world.restoreSpace(Space.dungeon((int) expected[1], (int) expected[2]), false, 0, 0);
            world.update(0);
            workers.drainAll();
            Map map = world.getMapFor(0, 0);
            assertNotNull(map, label);
            List<String> spawned = spawnedEntities();
            assertEquals(expected[3], java.util.Arrays.hashCode(map.tiles), "tiles " + label);
            assertEquals(expected[4], java.util.Arrays.hashCode(map.backTiles), "back tiles " + label);
            assertEquals(expected[5], spawned.size(), "spawn count " + label);
            assertEquals(expected[6], String.join("\n", spawned).hashCode(), "spawn list " + label);
        }
    }

    // ---- threaded against synchronous ----------------------------------------------------------------------------------

    /** Null when the two folders hold the same files with the same bytes, else what differs. */
    private static String differences(FileHandle a, FileHandle b) {
        FileHandle[] left = a.list(), right = b.list();
        java.util.Arrays.sort(left, (x, y) -> x.name().compareTo(y.name()));
        java.util.Arrays.sort(right, (x, y) -> x.name().compareTo(y.name()));
        StringBuilder out = new StringBuilder();
        java.util.Set<String> names = new java.util.TreeSet<>();
        for (FileHandle f : left) names.add(f.name());
        for (FileHandle f : right) names.add(f.name());
        for (String name : names) {
            FileHandle x = a.child(name), y = b.child(name);
            if (!x.exists() || !y.exists()) out.append(name).append(x.exists() ? " only in the first; " : " only in the second; ");
            else if (!java.util.Arrays.equals(x.readBytes(), y.readBytes())) {
                out.append(name).append(" differs (").append(x.length()).append(" vs ").append(y.length()).append(" bytes");
                byte[] p = x.readBytes(), q = y.readBytes();
                int shown = 0, count = 0;
                for (int k = 0; k < Math.min(p.length, q.length); k++) {
                    if (p[k] != q[k]) {
                        count++;
                        if (shown++ < 4) out.append(", @").append(k).append(' ').append(p[k]).append("!=").append(q[k]);
                    }
                }
                out.append(", ").append(count).append(" bytes differ); ");
            }
        }
        return out.length() == 0 ? null : out.toString();
    }

    /** Plays the same new game in a mode: the surface streams in, then the player goes down into the spawn column's dungeon. */
    private void playSurfaceThenDungeon(String name, boolean threadedJobs) {
        start(name, 4242, threadedJobs);
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        pumpUntil("placement on the surface", () -> placed(player));
        // Where the player stands decides which chunks stream, so no falling: the number of frames differs per mode.
        player.remove(Physics.class);
        int cy = (int) player.getComponent(Position.class).pos.y / 128;
        int rows = Math.min(Space.SURFACE_CHUNKS_Y - 1, cy + OverworldSystem.LOAD_RADIUS_Y)
                - Math.max(0, cy - OverworldSystem.LOAD_RADIUS_Y) + 1;
        pumpUntil("surface streamed in", () -> world.size() == (2 * OverworldSystem.LOAD_RADIUS_X + 1) * rows);
        workers.drainAll();
        plainSprites();
        world.travel(Space.dungeon(SurfaceGenerator.spawnColumn(), 0), Arrival.index(Arrival.TOP));
        pumpUntil("placement in the dungeon", () -> placed(player) && world.isChunkReady(0, 0));
        player.remove(Physics.class);
        workers.drainAll();
        plainSprites();
        world.travel(Space.surface(), world.surfaceReturnArrival());
        pumpUntil("back on the surface", () -> placed(player) && world.space().kind == Space.Kind.SURFACE);
        player.remove(Physics.class);
        workers.drainAll();
        assertEquals(world.size(), world.trackedChunks(), "no request or save left over");
        world.saveLoadedChunks();
    }

    @Test
    void threadedAndSynchronousModesWriteIdenticalFiles() {
        playSurfaceThenDungeon("sync", false);
        FileHandle syncFolder = folder;
        playSurfaceThenDungeon("threaded", true);
        FileHandle threadedFolder = folder;

        FileHandle surfaceSync = syncFolder.child("surface"), surfaceThreaded = threadedFolder.child("surface");
        assertTrue(surfaceSync.list().length > 0, "chunks were saved");
        assertNull(differences(surfaceSync, surfaceThreaded), "surface chunks: same files, byte for byte");
        FileHandle dungeonSync = syncFolder.child("dungeon_32").child("level_0");
        assertTrue(dungeonSync.exists());
        assertNull(differences(dungeonSync, threadedFolder.child("dungeon_32").child("level_0")),
                "the dungeon level: same files, byte for byte");
    }

    // ---- ordering ------------------------------------------------------------------------------------------------------

    /** Records where each phase ran. */
    private static final class TraceJob implements WorldJob {
        final int number;
        final long computeMillis;
        final List<Integer> commits;
        final boolean fail;
        Thread prepareThread, computeThread, commitThread;
        Throwable failure;
        boolean committed;

        TraceJob(int number, long computeMillis, boolean fail, List<Integer> commits) {
            this.number = number;
            this.computeMillis = computeMillis;
            this.fail = fail;
            this.commits = commits;
        }

        @Override public void prepare() { prepareThread = Thread.currentThread(); }

        @Override public void compute() {
            computeThread = Thread.currentThread();
            try {
                Thread.sleep(computeMillis);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
            if (fail) throw new IllegalStateException("job " + number + " fails");
        }

        @Override public void commit() {
            commitThread = Thread.currentThread();
            committed = true;
            commits.add(number);
        }

        @Override public void failed(Throwable error) {
            commitThread = Thread.currentThread();
            failure = error;
            commits.add(number);
        }

        @Override public float progress() { return 0f; }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void jobsCommitInSubmissionOrderOnTheMainThread(boolean threadedJobs) {
        start("order", 1, threadedJobs);
        List<Integer> commits = new ArrayList<>();
        List<TraceJob> jobs = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            // Early jobs are the slowest: a pipeline that committed by completion time would reorder them.
            jobs.add(new TraceJob(i, 12 - i, i == 5, commits));
            workers.submit(jobs.get(i));
        }
        assertEquals(12, workers.pendingJobs());
        pumpUntil("all jobs committed", () -> workers.pendingJobs() == 0);
        List<Integer> expected = new ArrayList<>();
        for (int i = 0; i < 12; i++) expected.add(i);
        assertEquals(expected, commits);
        Thread main = Thread.currentThread();
        for (TraceJob job : jobs) {
            assertSame(main, job.prepareThread);
            assertSame(main, job.commitThread);
            if (threadedJobs) {
                assertNotSame(main, job.computeThread);
                assertTrue(job.computeThread.isDaemon(), "the world-job thread must not keep the JVM alive");
            } else {
                assertSame(main, job.computeThread);
            }
            if (job.number == 5) {
                assertFalse(job.committed, "a job whose compute threw is not committed");
                assertNotNull(job.failure, "its failure reaches the main thread");
            } else {
                assertTrue(job.committed);
                assertNull(job.failure);
            }
        }
    }

    @Test
    void synchronousModeRunsOneJobPerUpdate() {
        start("onePerUpdate", 1, false);
        List<Integer> commits = new ArrayList<>();
        for (int i = 0; i < 3; i++) workers.submit(new TraceJob(i, 0, false, commits));
        frame();
        assertEquals(1, commits.size());
        frame();
        assertEquals(2, commits.size());
        frame();
        assertEquals(3, commits.size());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aChunkReloadedRightAfterItsUnloadReturnsTheSavedData(boolean threadedJobs) {
        start("reload", 4242, threadedJobs);
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        pumpUntil("placement", () -> placed(player));
        // Keep the player where it is: a falling player would walk out of the chunk's radius over the many frames spun here.
        player.remove(Physics.class);
        float px = player.getComponent(Position.class).pos.x, py = player.getComponent(Position.class).pos.y;
        int cx = (int) px / 128, cy = (int) py / 128;
        pumpUntil("the player's chunk", () -> world.isChunkReady(cx, cy));
        int tileX = cx * 128 + 5, tileY = cy * 128 + 60;
        int generated = world.getBlock(tileX, tileY);

        int expected = generated;
        for (int i = 0; i < 60; i++) {
            int marker = Blocks.STONE + 1 + (i % 60);
            if (marker == expected) marker++;
            world.getMapFor(tileX, tileY).set(tileX, tileY, marker);
            world.getMapFor(tileX, tileY).setBG(tileX, tileY, Blocks.DIRT + 1 + i % 60);
            expected = marker;
            world.unloadChunk(cx, cy);
            assertEquals(ChunkState.SAVING, world.chunkState(cx, cy));
            // Nothing may load it before the save has committed.
            final int round = i;
            try {
                pumpUntil("the chunk again", () -> world.chunkState(cx, cy) == ChunkState.LOADED && world.isChunkReady(cx, cy));
            } catch (AssertionError e) {
                throw new AssertionError("round " + round + " state " + world.chunkState(cx, cy) + " ready " + world.isChunkReady(cx, cy) + " : " + e.getMessage());
            }
            assertEquals(expected, world.getBlock(tileX, tileY), "round " + i + ": the saved edit, not stale or generated data");
            assertEquals(Blocks.DIRT + 1 + i % 60, world.getMapFor(tileX, tileY).getBackground(tileX, tileY), "round " + i);
        }
        assertNotEquals(generated, world.getBlock(tileX, tileY));
        workers.drainAll();
        assertEquals(world.size(), world.trackedChunks());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void travellingWhileJobsAreInFlightNeverAttachesOldChunksAndLeaksNothing(boolean threadedJobs) {
        start("travel", 4242, threadedJobs);
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        for (int i = 0; i < 6; i++) frame();
        assertTrue(workers.pendingJobs() > 0, "surface jobs are still in flight");

        world.travel(Space.dungeon(9, 0), Arrival.index(Arrival.TOP));
        pumpUntil("placement in the dungeon", () -> placed(player) && world.isChunkReady(0, 0));
        workers.drainAll();
        assertEquals(Space.Kind.DUNGEON, world.space().kind);
        assertEquals(1, world.size(), "only the dungeon's chunk is loaded");
        assertEquals(256, world.getMapFor(0, 0).width);
        assertEquals(1, engine.getEntitiesFor(Family.all(Map.class).get()).size(), "no surface chunk was attached");
        assertEquals(world.size(), world.trackedChunks(), "no generating, loading or saving state left over");
        assertEquals(0, workers.pendingJobs());

        // And back, with the dungeon's jobs and the surface saves racing.
        world.travel(Space.surface(), world.surfaceReturnArrival());
        for (int i = 0; i < 3; i++) frame();
        world.travel(Space.dungeon(9, 0), Arrival.index(Arrival.TOP));
        pumpUntil("placement in the dungeon again", () -> placed(player) && world.isChunkReady(0, 0));
        workers.drainAll();
        assertEquals(1, world.size());
        assertEquals(1, engine.getEntitiesFor(Family.all(Map.class).get()).size());
        assertEquals(world.size(), world.trackedChunks());
        for (Entity door : engine.getEntitiesFor(Family.all(Door.class).get())) {
            assertNotEquals(Door.Kind.ENTER_DUNGEON, door.getComponent(Door.class).kind, "no surface entity came along");
        }
    }

    @Test
    void aLoadThatFailsIsLoggedAndRequestedAgainLater() {
        // Synchronous mode, so that the file can be pulled out from under the queued job deterministically.
        start("failure", 4242, false);
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        pumpUntil("placement", () -> placed(player));
        player.remove(Physics.class);
        int cx = (int) player.getComponent(Position.class).pos.x / 128;
        int cy = (int) player.getComponent(Position.class).pos.y / 128;
        int other = cx + 2;
        pumpUntil("the neighbour", () -> world.isChunkReady(other, cy));
        world.unloadChunk(other, cy);
        // It is saved, then requested again (it is in the load radius): wait for that load to be queued.
        pumpUntil("its reload to be queued", () -> world.chunkState(other, cy) == ChunkState.LOADING);
        FileHandle mapFile = Space.surface().chunkFile(folder, other, cy, "map");
        assertTrue(mapFile.exists());
        assertTrue(mapFile.delete(), "the file was valid when requested, it is gone when the job reads it");

        frame(); // the job fails
        assertEquals(0, workers.pendingJobs());
        assertNull(world.chunkState(other, cy), "forgotten, so that it can be requested again");
        assertNull(world.getMapFor(other * 128, cy * 128), "nothing was attached for the failed load");
        // After the retry delay the missing file means the chunk is generated afresh.
        pumpUntil("the chunk back", () -> world.isChunkReady(other, cy));
        workers.drainAll();
        assertEquals(world.size(), world.trackedChunks());
    }

    @Test
    void anUnusableMapFileIsSetAsideAndTheChunkGeneratedAfresh() {
        start("garbage", 4242, false);
        PooledEntity player = addPlayer(10, 10);
        world.enterNewGameSpace();
        pumpUntil("placement", () -> placed(player));
        player.remove(Physics.class);
        int cx = (int) player.getComponent(Position.class).pos.x / 128;
        int cy = (int) player.getComponent(Position.class).pos.y / 128;
        int other = cx + 2;
        pumpUntil("the neighbour", () -> world.isChunkReady(other, cy));
        world.unloadChunk(other, cy);
        pumpUntil("its reload to be queued", () -> world.chunkState(other, cy) == ChunkState.LOADING);
        // Not a map file at all. Streaming only checks that the file exists (reading it costs main-thread time); the load
        // job finds out, on the worker, and sets the file aside.
        FileHandle mapFile = Space.surface().chunkFile(folder, other, cy, "map");
        mapFile.writeBytes(new byte[] {1, 2, 3}, false);

        frame();
        assertNull(world.chunkState(other, cy), "the failed load is forgotten");
        assertFalse(mapFile.exists());
        assertTrue(mapFile.sibling(mapFile.name() + ".bad").exists(), "the unusable file is kept aside");
        pumpUntil("the chunk back, generated afresh", () -> world.isChunkReady(other, cy));
        workers.drainAll();
        assertEquals(world.size(), world.trackedChunks());
    }

    // ---- projectiles saved in flight ---------------------------------------------------------------------------------

    @Test
    void aProjectileRestoredFromASaveLandsAsAnItemInsteadOfCrashing() {
        com.niz.render.anim.Animations.anim = new com.badlogic.gdx.utils.IntMap<>();
        start("projectile", 1, false);
        PooledEntity projectile = engine.createEntity();
        projectile.add(Position.class).pos.set(30.5f, 40f);
        projectile.add(Physics.class);
        projectile.add(Body.class);
        projectile.add(SpriteAnimation.class); // as restored: its (transient) guides are empty
        Item item = projectile.add(Item.class);
        item.set(16, 1, .5f);
        ActionList actions = projectile.add(ActionList.class);
        actions.addToStart(new AProjectile());
        engine.addEntity(projectile);
        actions.engine = engine;
        actions.e = projectile;

        actions.update(1f / 60);
        assertNull(projectile.getComponent(Physics.class), "the flight is over");
        assertFalse(actions.containsAction(AProjectile.class));
        assertTrue(actions.containsAction(AItemOnGround.class), "the item lies on the ground");
        assertEquals(1, projectile.getComponent(Item.class).count, "and is still the thrown item");
        actions.update(1f / 60);
        assertNotNull(projectile.getComponent(PickUp.class), "where it can be picked up again");
    }
}
