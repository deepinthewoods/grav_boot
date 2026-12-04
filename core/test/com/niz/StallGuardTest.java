package com.niz;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.signals.Listener;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.niz.app.Main;
import com.niz.app.Simulation;
import com.niz.game.FixedStep;
import com.niz.game.GameEngine;
import com.niz.game.component.Physics;
import com.niz.game.component.Player;
import com.niz.game.component.PlaceAtStartPoint;
import com.niz.game.component.Position;
import com.niz.game.system.PathfindingUpdateSystem;
import com.niz.game.system.RandomMapUpdateSystem;
import com.niz.game.system.WorkerSystem;
import com.niz.util.SimplexNoise;
import com.niz.world.WorldDefinition;
import com.niz.world.WorldJob;
import com.niz.world.map.Arrival;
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
import java.util.List;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The chunk buffer guard: while a chunk in the 3x3 around a player is not ready, the fixed simulation holds and the
 * stalled flag and event are raised; the chunks it waits for jump the job queue; it resumes by itself.
 */
class StallGuardTest extends HeadlessTest {
    @TempDir File directory;
    private GameEngine engine;
    private OverworldSystem world;
    private WorkerSystem workers;
    private FixedStep fixedStep;
    private boolean threaded;
    private int ticks;
    private final List<Boolean> events = new ArrayList<>();

    @AfterEach
    void tearDown() {
        if (engine != null) engine.dispose();
    }

    private void start(String name, boolean threadedJobs) {
        if (engine != null) engine.dispose();
        threaded = threadedJobs;
        FileHandle folder = Gdx.files.absolute(new File(directory, name).getAbsolutePath());
        WorldDefinition definition = new WorldDefinition();
        definition.set(4242, "test");
        definition.folder = folder;
        engine = Simulation.headless(Gdx.files.local("../android/assets"), definition, threadedJobs);
        world = engine.getSystem(OverworldSystem.class);
        world.simplexNoise = new SimplexNoise(definition.seed);
        world.setProcessing(true);
        workers = engine.getSystem(WorkerSystem.class);
        engine.getSystem(PathfindingUpdateSystem.class).setProcessing(false);
        engine.getSystem(RandomMapUpdateSystem.class).setProcessing(false);
        fixedStep = new FixedStep(engine);
        ticks = 0;
        events.clear();
        Listener<Boolean> listener = (signal, stall) -> events.add(stall);
        engine.events.worldStalled.add(listener);
    }

    /** One game frame as GameLoop plays it: the ticks the frame is worth (none when stalled), then the render pass. */
    private int frame() {
        int ran = fixedStep.advance(Main.timeStep + 0.0001f, Main.timeStep, null);
        ticks += ran;
        engine.render(Main.timeStep);
        if (threaded) Thread.yield();
        return ran;
    }

    private void pumpUntil(String what, BooleanSupplier done) {
        long deadline = System.nanoTime() + 8_000_000_000L;
        while (System.nanoTime() < deadline) {
            if (done.getAsBoolean()) return;
            frame();
        }
        fail("Timed out waiting for " + what + " (pending jobs " + workers.pendingJobs() + ", loaded " + world.size() + ")");
    }

    private PooledEntity addPlayer(float x, float y) {
        PooledEntity player = engine.createEntity();
        player.add(Player.class);
        player.add(Position.class).pos.set(x, y);
        player.add(Physics.class);
        engine.addEntity(player);
        return player;
    }

    private void assertRequiredChunksReady(int cx, int cy) {
        for (int x = cx - 1; x <= cx + 1; x++) {
            for (int y = cy - 1; y <= cy + 1; y++) assertTrue(world.isChunkReady(x, y), "chunk " + x + "," + y);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void simulationHoldsUntilTheChunksAroundThePlayerAreIn(boolean threadedJobs) {
        start("hold" + threadedJobs, threadedJobs);
        world.restoreSpace(Space.surface(), false, 0, 0);
        int x = SurfaceGenerator.spawnX(), y = SurfaceGenerator.naturalTop(world.simplexNoise, x) + 2;
        PooledEntity player = addPlayer(x, y);
        player.remove(Physics.class);
        engine.flushOperations();

        // The first frame's tick runs before the render pass has noticed that the chunks are missing.
        assertEquals(1, frame());
        assertTrue(world.isStalled());
        long tickBefore = engine.tick;
        assertTrue(engine.loop.worldStalled);
        assertEquals(List.of(true), events, "the event is raised once, at the start of the stall");
        for (int i = 0; i < 3 && world.isStalled(); i++) assertEquals(0, frame());
        assertEquals(tickBefore, engine.tick, "the simulation clock does not advance while stalled");

        int cx = x / Space.SURFACE_CHUNK_SIZE, cy = y / Space.SURFACE_CHUNK_SIZE;
        pumpUntil("the stall to end", () -> !world.isStalled());
        assertRequiredChunksReady(cx, cy);
        assertFalse(engine.loop.worldStalled);
        assertEquals(List.of(true, false), events, "and once more when it ends");
        assertTrue(frame() > 0, "ticks run again");
        assertEquals(tickBefore + 1, engine.tick);
        assertTrue(ticks > 0);
    }

    @Test
    void theChunksTheStallWaitsForCommitBeforeTheRestOfTheLoadRadius() {
        start("priority", false);
        world.restoreSpace(Space.surface(), false, 0, 0);
        int x = SurfaceGenerator.spawnX(), y = SurfaceGenerator.naturalTop(world.simplexNoise, x) + 2;
        addPlayer(x, y).remove(Physics.class);
        engine.flushOperations();
        // The load radius is 5x3 chunks around the player, but only the 3x3 are required.
        frame();
        pumpUntil("the stall to end", () -> !world.isStalled());
        int required = 9;
        assertTrue(world.size() < (2 * OverworldSystem.LOAD_RADIUS_X + 1) * (2 * OverworldSystem.LOAD_RADIUS_Y + 1),
                "the simulation resumed before the rest of the load radius was in (loaded " + world.size() + ")");
        assertTrue(world.size() >= required);
    }

    @Test
    void movingIntoAnUnloadedAreaHoldsTheSimulationAgain() {
        start("move", false);
        world.restoreSpace(Space.surface(), false, 0, 0);
        int x = SurfaceGenerator.spawnX(), y = SurfaceGenerator.naturalTop(world.simplexNoise, x) + 2;
        PooledEntity player = addPlayer(x, y);
        player.remove(Physics.class);
        engine.flushOperations();
        frame();
        pumpUntil("the first stall to end", () -> !world.isStalled());
        pumpUntil("streaming to settle", () -> workers.pendingJobs() == 0);

        // Run 30 chunks east in one go (the way a fast player or a teleport would).
        player.getComponent(Position.class).pos.x += 30 * Space.SURFACE_CHUNK_SIZE;
        long tick = engine.tick;
        int zero = frame();
        assertEquals(1, zero, "this frame's tick ran before the world noticed");
        assertTrue(world.isStalled());
        assertEquals(0, frame());
        assertEquals(tick + 1, engine.tick);
        pumpUntil("the second stall to end", () -> !world.isStalled());
        assertRequiredChunksReady((int) player.getComponent(Position.class).pos.x / Space.SURFACE_CHUNK_SIZE, y / Space.SURFACE_CHUNK_SIZE);
        assertEquals(List.of(true, false, true, false), events);
    }

    @Test
    void theMenuAndAWorldWithoutPlayersNeverStall() {
        start("menu", false);
        // Menu space, with a player: the character select screen.
        PooledEntity player = addPlayer(10, 10);
        player.remove(Physics.class);
        engine.flushOperations();
        for (int i = 0; i < 5; i++) assertTrue(frame() > 0);
        assertFalse(world.isStalled());
        // Surface, nobody to wait for.
        engine.removeEntity(player);
        engine.flushOperations();
        world.restoreSpace(Space.surface(), false, 0, 0);
        for (int i = 0; i < 5; i++) assertTrue(frame() > 0);
        assertFalse(world.isStalled());
        assertTrue(events.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void aPlayerWaitingToBePlacedIsGatedOnItsTargetAndStillGetsPlaced(boolean threadedJobs) {
        start("place" + threadedJobs, threadedJobs);
        PooledEntity player = addPlayer(10, 10);
        player.remove(Physics.class);
        engine.flushOperations();
        world.enterNewGameSpace();
        // The placement is a fixed-tick system: the guard has to let the ticks run once the target's chunks are in.
        pumpUntil("placement on the surface", () -> player.getComponent(PlaceAtStartPoint.class) == null);
        assertFalse(world.isStalled());
        int cx = (int) player.getComponent(Position.class).pos.x / Space.SURFACE_CHUNK_SIZE;
        int cy = (int) player.getComponent(Position.class).pos.y / Space.SURFACE_CHUNK_SIZE;
        assertRequiredChunksReady(cx, cy);
        assertEquals(Boolean.TRUE, events.get(0), "it stalled while the chunks were missing");
        assertEquals(Boolean.FALSE, events.get(events.size() - 1));

        // And into a dungeon: its one chunk is the required set.
        world.travel(Space.dungeon(SurfaceGenerator.spawnColumn(), 0), Arrival.index(Arrival.TOP));
        pumpUntil("placement in the dungeon", () -> player.getComponent(PlaceAtStartPoint.class) == null);
        assertTrue(world.isChunkReady(0, 0));
        assertFalse(world.isStalled());
    }

    // ---- job priority ----------------------------------------------------------------------------------------------

    private static final class OrderJob implements WorldJob {
        final int number;
        final List<Integer> commits;
        volatile boolean urgent;

        OrderJob(int number, List<Integer> commits) {
            this.number = number;
            this.commits = commits;
        }

        @Override public void prepare() { }

        @Override public void compute() {
            try {
                Thread.sleep(8);
            } catch (InterruptedException e) {
                throw new RuntimeException(e);
            }
        }

        @Override public void commit() { commits.add(number); }

        @Override public void failed(Throwable error) { commits.add(number); }

        @Override public boolean urgent() { return urgent; }

        @Override public float progress() { return 0f; }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void urgentJobsJumpTheQueueAndTheRestKeepTheirOrder(boolean threadedJobs) {
        start("urgent" + threadedJobs, threadedJobs);
        List<Integer> commits = new ArrayList<>();
        for (int i = 0; i < 8; i++) {
            OrderJob job = new OrderJob(i, commits);
            job.urgent = i == 6 || i == 7;
            workers.submit(job);
        }
        pumpUntil("all jobs committed", () -> workers.pendingJobs() == 0);
        assertEquals(8, commits.size());
        // The first job may already be computing when the urgent ones arrive: they are first or second, never behind more.
        assertTrue(commits.indexOf(6) <= 1, "urgent job 6 commits among the first: " + commits);
        assertTrue(commits.indexOf(7) <= 2, "urgent job 7 commits among the first: " + commits);
        List<Integer> others = new ArrayList<>(commits);
        others.removeIf(n -> n >= 6);
        assertEquals(List.of(0, 1, 2, 3, 4, 5), others, "the others keep submission order");
    }
}
