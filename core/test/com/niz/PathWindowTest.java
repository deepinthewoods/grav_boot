package com.niz;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ai.pfa.Connection;
import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.FloatArray;
import com.niz.app.Main;
import com.niz.app.Simulation;
import com.niz.game.GameEngine;
import com.niz.game.action.impl.APathfindingJumpAndHold;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.impl.APathfindingLogBlocks;
import com.niz.game.component.Body;
import com.niz.game.component.Control;
import com.niz.game.component.Physics;
import com.niz.game.component.PathResult;
import com.niz.game.component.Pathfind;
import com.niz.game.component.Position;
import com.niz.game.pathfinding.AStar;
import com.niz.game.pathfinding.JumpPathConnection;
import com.niz.game.pathfinding.PathConnection;
import com.niz.game.pathfinding.PathGraph;
import com.niz.game.pathfinding.PathNode;
import com.niz.game.pathfinding.RunPathConnection;
import com.niz.game.system.PathfindingSystem;
import com.niz.game.system.PathfindingUpdateSystem;
import com.niz.game.system.WorkerSystem;
import com.niz.util.SimplexNoise;
import com.niz.world.WorldDefinition;
import com.niz.world.blocks.Blocks;
import com.niz.world.map.ChunkState;
import com.niz.world.map.Map;
import com.niz.world.map.OverworldSystem;
import com.niz.world.map.Space;
import com.niz.world.mapgen.SurfaceGenerator;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.*;

/** The window path graph: cells in a slot pool, activation with maps, border strips, edits, and searches in world coordinates. */
class PathWindowTest extends HeadlessTest {
    private static final int SEED = 4242;
    private static final int CELL = PathGraph.CELL;
    private static final int GROUND = 10;
    @TempDir File directory;
    private GameEngine engine;
    private OverworldSystem world;
    private WorkerSystem workers;
    private PathfindingUpdateSystem updater;
    private PathfindingSystem pathSys;
    private PathGraph graph;

    @BeforeEach
    void setUp() {
        WorldDefinition definition = new WorldDefinition();
        definition.set(SEED, "test");
        definition.folder = Gdx.files.absolute(directory.getAbsolutePath());
        engine = Simulation.headless(Gdx.files.local("../android/assets"), definition);
        world = engine.getSystem(OverworldSystem.class);
        world.simplexNoise = new SimplexNoise(definition.seed);
        workers = engine.getSystem(WorkerSystem.class);
        updater = engine.getSystem(PathfindingUpdateSystem.class);
        pathSys = engine.getSystem(PathfindingSystem.class);
        graph = pathSys.graph;
        registerJumps();
    }

    @AfterEach
    void tearDown() {
        engine.dispose();
    }

    /** A synthetic jump: up three, along nine, one down. Stands in for the arcs the character-select probes measure. */
    private void registerJumps() {
        int[][] arc = {{0, 0}, {1, 1}, {2, 2}, {3, 3}, {4, 3}, {5, 3}, {6, 2}, {7, 1}, {8, 0}, {9, -1}};
        Array<GridPoint2> blocks = new Array<>();
        FloatArray times = new FloatArray();
        for (int i = 0; i < arc.length; i++) {
            blocks.add(new GridPoint2(arc[i][0], arc[i][1]));
            times.add(i * .1f);
        }
        updater.registerJumpBlocks(blocks, times, APathfindingJumpAndHold.NORMAL_JUMP);
        updater.setJumpPaths();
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

    /** Rebuilds every dirty node, as the frames would over time. */
    private void build() {
        int guard = 0;
        while (updater.hasPendingWork()) {
            updater.update(0);
            assertTrue(++guard < 100000, "the graph never settled");
        }
    }

    /** Attaches a chunk of the active space whose ground is the rows below {@code groundTop}. */
    private Map attachChunk(int cx, int cy, int groundTop) {
        Map map = world.obtainChunk();
        map.offset.set(cx * map.width, cy * map.height);
        for (int lx = 0; lx < map.width; lx++) {
            for (int ly = 0; ly < Math.min(groundTop, map.height); ly++) map.tiles[ly + lx * map.width] = Blocks.STONE;
        }
        world.onFinishedMap(cx, cy, map);
        world.onChunkEntitiesReady(cx, cy);
        return map;
    }

    private void surfaceRow(int... cxs) {
        world.restoreSpace(Space.surface(), false, 0, 0);
        for (int cx : cxs) attachChunk(cx, 0, GROUND);
        build();
    }

    private PooledEntity walker(float x, float y) {
        PooledEntity e = engine.createEntity();
        e.add(Position.class).pos.set(x, y);
        e.add(Body.class).height = .5f;
        engine.addEntity(e);
        return e;
    }

    /** Asks for a path through the real system and returns the result (null when there is none). */
    private PathResult requestPath(PooledEntity e, int targetX, int targetY) {
        e.remove(PathResult.class);
        Pathfind request = engine.createComponent(Pathfind.class);
        request.targetX = targetX;
        request.targetY = targetY;
        e.add(request);
        pathSys.update(0);
        assertNull(e.getComponent(Pathfind.class), "a request is always consumed");
        return e.getComponent(PathResult.class);
    }

    private static void assertChain(PathResult result, int fromX, int fromY, int toX, int toY) {
        int n = result.path.getCount();
        assertTrue(n > 0);
        PathNode first = result.path.get(0).getFromNode();
        assertEquals(fromX, first.x);
        assertEquals(fromY, first.y);
        for (int i = 0; i < n - 1; i++) {
            PathNode to = result.path.get(i).getToNode(), next = result.path.get(i + 1).getFromNode();
            assertEquals(to.x, next.x, "connection " + i + " leads into the next one");
            assertEquals(to.y, next.y);
        }
        PathNode last = result.path.get(n - 1).getToNode();
        assertEquals(toX, last.x);
        assertEquals(toY, last.y);
    }

    private static boolean inCell(PathNode node, int cx, int cy) {
        return node.x >= cx * CELL && node.x < (cx + 1) * CELL && node.y >= cy * CELL && node.y < (cy + 1) * CELL;
    }

    /** Counts the connections of every active node in the columns/rows given that point into a cell. */
    private int connectionsInto(int cx, int cy, int x0, int x1, int y0, int y1) {
        int count = 0;
        for (int x = x0; x < x1; x++) {
            for (int y = y0; y < y1; y++) {
                PathNode node = graph.getNode(x, y);
                if (node == null || node.connections == null) continue;
                for (Connection<PathNode> c : node.connections) if (inCell(c.getToNode(), cx, cy)) count++;
            }
        }
        return count;
    }

    private static boolean hasConnection(PathNode from, Class<?> type, int toX, int toY) {
        if (from == null || from.connections == null) return false;
        for (Connection<PathNode> c : from.connections) {
            if (type.isInstance(c) && c.getToNode().x == toX && c.getToNode().y == toY) return true;
        }
        return false;
    }

    // --- the slot pool ---

    @Test
    void slotsNeverCollideUnderTheStreamingRadii() {
        assertTrue(2 * OverworldSystem.UNLOAD_RADIUS_X + 1 <= PathGraph.SX, "the unload box fits the pool horizontally");
        assertTrue(2 * OverworldSystem.UNLOAD_RADIUS_Y + 1 <= PathGraph.SY, "and vertically");
        Space surface = Space.surface();
        for (int fx = 0; fx < surface.chunksX; fx++) {
            for (int fy = 0; fy < surface.chunksY; fy++) {
                Set<Integer> slots = new HashSet<>();
                // Every chunk streaming can keep for a focus chunk: its unload box, clamped to the world.
                for (int cx = Math.max(0, fx - OverworldSystem.UNLOAD_RADIUS_X);
                        cx <= Math.min(surface.chunksX - 1, fx + OverworldSystem.UNLOAD_RADIUS_X); cx++) {
                    for (int cy = Math.max(0, fy - OverworldSystem.UNLOAD_RADIUS_Y);
                            cy <= Math.min(surface.chunksY - 1, fy + OverworldSystem.UNLOAD_RADIUS_Y); cy++) {
                        assertTrue(slots.add(PathGraph.slotOf(cx, cy)), "cells collide around focus " + fx + "," + fy);
                    }
                }
            }
        }
        // A 256x256 map covers 2x2 cells.
        Set<Integer> slots = new HashSet<>();
        for (int cx = 0; cx < 2; cx++) for (int cy = 0; cy < 2; cy++) assertTrue(slots.add(PathGraph.slotOf(cx, cy)));
        assertEquals(PathGraph.NODE_COUNT, PathGraph.SLOTS * CELL * CELL);
    }

    @Test
    void aSlotKeptByAStaleMapIsEvictedInsteadOfShared() {
        world.restoreSpace(Space.surface(), false, 0, 0);
        attachChunk(1, 1, GROUND);
        assertTrue(graph.isActive(1, 1));
        // Same slot: 8 cells right and 6 up, which only a focus that jumped can have.
        int cx = 1 + PathGraph.SX, cy = 1;
        attachChunk(cx, cy, GROUND);
        assertTrue(graph.isActive(cx, cy));
        assertFalse(graph.isActive(1, 1), "the older cell gave way");
        assertNull(graph.getNode(CELL + 3, CELL + 3));
        assertEquals(cx * CELL + 3, graph.getNode(cx * CELL + 3, CELL + 3).x);
        assertEquals(1, graph.activeCells());
    }

    // --- paths across borders ---

    @Test
    void pathAcrossAChunkBorderOnTheSurfaceUsesWorldCoordinates() {
        surfaceRow(0, 1);
        assertEquals(2, graph.activeCells());
        PathNode node = graph.getNode(130, GROUND);
        assertEquals(130, node.x, "nodes carry world x");
        assertEquals(GROUND, node.y);
        assertTrue(node.hasFloor);
        assertNull(graph.getNode(256, GROUND), "no map is loaded there");

        PooledEntity e = walker(120.5f, GROUND + .5f);
        PathResult result = requestPath(e, 136, GROUND);
        assertNotNull(result, "a path across the border between chunk 0 and chunk 1");
        assertChain(result, 120, GROUND, 136, GROUND);
        boolean crosses = false;
        for (Connection<PathNode> c : result.path) {
            crosses |= c.getFromNode().x < CELL && c.getToNode().x >= CELL;
            assertEquals(c.getToNode().x, graph.getNode(c.getToNode().x, c.getToNode().y).x);
        }
        assertTrue(crosses);
    }

    @Test
    void pathAcrossTheCellBorderInsideASingleDungeonMap() {
        world.restoreSpace(Space.dungeon(1, 0), false, 0, 0);
        attachChunk(0, 0, GROUND);
        assertTrue(graph.isActive(0, 0) && graph.isActive(1, 0) && graph.isActive(0, 1) && graph.isActive(1, 1),
                "a 256x256 map covers 2x2 cells");
        build();
        PooledEntity e = walker(120.5f, GROUND + .5f);
        PathResult result = requestPath(e, 140, GROUND);
        assertNotNull(result);
        assertChain(result, 120, GROUND, 140, GROUND);
        // Nothing runs off the map: past its edge there are no nodes.
        assertNull(graph.getNode(256, GROUND));
        assertFalse(hasConnection(graph.getNode(255, GROUND), RunPathConnection.class, 256, GROUND));
    }

    @Test
    void unloadedStartOrTargetGivesNoPathAndConsumesTheRequest() {
        surfaceRow(0, 1);
        PooledEntity inside = walker(120.5f, GROUND + .5f);
        assertNull(requestPath(inside, 600, GROUND), "the target is in a chunk that is not loaded");
        PooledEntity outside = walker(900.5f, GROUND + .5f);
        assertNull(requestPath(outside, 130, GROUND), "the start is in a chunk that is not loaded");
    }

    @Test
    void aSearchStopsAtTheExpansionCap() {
        surfaceRow(0, 1, 2);
        AStar<PathNode> finder = new AStar<>(graph, false);
        finder.maxExpandedNodes = 50;
        DefaultGraphPath<Connection<PathNode>> out = new DefaultGraphPath<>();
        // Walled in: the target is unreachable, so only the cap ends the search.
        for (int y = GROUND; y < GROUND + 40; y++) {
            world.getMapFor(300, 0).set(300, y, Blocks.STONE);
            world.getMapFor(300, 0).set(302, y, Blocks.STONE);
        }
        build();
        assertFalse(finder.searchConnectionPath(graph.getNode(100, GROUND), graph.getNode(301, GROUND + 1),
                pathSys.heuristic, out));
        assertEquals(51, finder.lastExpanded);
        assertEquals(AStar.MAX_EXPANDED_NODES, new AStar<>(graph, false).maxExpandedNodes);
    }

    // --- detach and re-attach ---

    @Test
    void detachingANeighbourRemovesConnectionsIntoItAndAttachingRestoresThem() {
        surfaceRow(0, 1, 2);
        PathNode edge = graph.getNode(255, GROUND);
        assertTrue(hasConnection(edge, RunPathConnection.class, 256, GROUND), "runs from chunk 1 into chunk 2");
        assertTrue(connectionsInto(2, 0, 0, 2 * CELL, 0, CELL) > 0);

        world.unloadChunk(2, 0);
        // The connections are gone as soon as the chunk is detached, before any rebuild.
        assertFalse(graph.isActive(2, 0));
        assertEquals(0, connectionsInto(2, 0, 0, 2 * CELL, 0, CELL), "no node of a live cell points into the detached cell");
        assertNull(graph.getNode(256, GROUND));
        Map one = world.getMapFor(130, 0);
        assertTrue(one.dirtyPath.get(127 + GROUND * CELL), "the border strip of chunk 1 is dirty again");
        pumpUntil("the save", () -> world.chunkState(2, 0) == null);
        build();
        assertEquals(0, connectionsInto(2, 0, 0, 2 * CELL, 0, CELL));
        assertFalse(hasConnection(graph.getNode(255, GROUND), RunPathConnection.class, 256, GROUND));
        assertTrue(hasConnection(graph.getNode(254, GROUND), RunPathConnection.class, 255, GROUND), "chunk 1 itself is intact");

        attachChunk(2, 0, GROUND);
        assertTrue(graph.isActive(2, 0));
        build();
        assertTrue(hasConnection(graph.getNode(255, GROUND), RunPathConnection.class, 256, GROUND), "the border connection came back");
        assertTrue(hasConnection(graph.getNode(256, GROUND), RunPathConnection.class, 255, GROUND));
        PooledEntity e = walker(250.5f, GROUND + .5f);
        assertChain(requestPath(e, 262, GROUND), 250, GROUND, 262, GROUND);
    }

    @Test
    void aPathResultSurvivesTheGraphRecyclingItsConnections() {
        surfaceRow(0, 1);
        PooledEntity e = walker(120.5f, GROUND + .5f);
        PathResult result = requestPath(e, 136, GROUND);
        assertChain(result, 120, GROUND, 136, GROUND);
        // Detach and re-attach the chunk the path ends in: nodes and connections are freed and reused.
        world.unloadChunk(1, 0);
        pumpUntil("the save", () -> world.chunkState(1, 0) == null);
        attachChunk(1, 0, GROUND + 3);
        build();
        assertChain(result, 120, GROUND, 136, GROUND);
        for (Connection<PathNode> c : result.path) assertTrue(((PathConnection<PathNode>) c).from != ((PathConnection<PathNode>) c).to);
    }

    // --- block edits ---

    @Test
    void addingAWallRedirtiesAndBlocksThePathRemovingItRestoresIt() {
        surfaceRow(0, 1);
        Map zero = world.getMapFor(10, 0), one = world.getMapFor(130, 0);
        PooledEntity e = walker(125.5f, GROUND + .5f);
        assertNotNull(requestPath(e, 135, GROUND));
        assertTrue(zero.dirtyPath.nextSetBit(0) == -1 && one.dirtyPath.nextSetBit(0) == -1, "everything is built");

        // A wall too high to jump, in chunk 1: nodes of chunk 0 within the jump reach must be rebuilt too.
        for (int y = GROUND; y < GROUND + 40; y++) one.set(130, y, Blocks.STONE);
        assertTrue(zero.dirtyPath.get(122 + GROUND * CELL), "a node of the neighbouring chunk within reach is dirty");
        assertTrue(one.dirtyPath.get(2 + GROUND * CELL));
        assertFalse(zero.dirtyPath.get(2 + GROUND * CELL), "but not one far away");
        assertTrue(hasConnection(graph.getNode(129, GROUND), RunPathConnection.class, 130, GROUND), "stale until rebuilt");
        build();
        assertFalse(hasConnection(graph.getNode(129, GROUND), RunPathConnection.class, 130, GROUND));
        assertNull(requestPath(e, 135, GROUND), "walled off");

        for (int y = GROUND; y < GROUND + 40; y++) one.set(130, y, Blocks.AIR);
        build();
        assertTrue(hasConnection(graph.getNode(129, GROUND), RunPathConnection.class, 130, GROUND));
        assertChain(requestPath(e, 135, GROUND), 125, GROUND, 135, GROUND);
    }

    @Test
    void removingAFloorTileMakesThePathJumpTheGap() {
        surfaceRow(0, 1);
        Map one = world.getMapFor(130, 0);
        PooledEntity e = walker(125.5f, GROUND + .5f);
        PathResult before = requestPath(e, 135, GROUND);
        assertNotNull(before);
        assertTrue(hasConnection(graph.getNode(129, GROUND), RunPathConnection.class, 130, GROUND));

        one.set(130, GROUND - 1, Blocks.AIR);
        build();
        assertFalse(hasConnection(graph.getNode(129, GROUND), RunPathConnection.class, 130, GROUND), "no floor to run onto");
        assertFalse(graph.getNode(130, GROUND).hasFloor);
        PathResult after = requestPath(e, 135, GROUND);
        assertNotNull(after, "the gap can be jumped");
        assertChain(after, 125, GROUND, 135, GROUND);
        boolean jumps = false;
        for (Connection<PathNode> c : after.path) jumps |= c instanceof JumpPathConnection;
        assertTrue(jumps);

        // Only foreground solidity counts: a back wall in the gap changes nothing.
        one.setBG(130, GROUND, Blocks.STONE);
        assertFalse(one.dirtyPath.get(2 + GROUND * CELL));
    }

    // --- the jump probes ---

    @Test
    void aProbeThatEndsRegistersItsJumpAndAnInterruptedOneDoesNot() {
        int before = updater.jumpTableCount();
        assertEquals(1, before);
        PooledEntity probe = engine.createEntity();
        Position position = probe.add(Position.class);
        position.pos.set(20, 10);
        probe.add(Body.class);
        probe.add(Control.class);
        probe.add(Physics.class);
        ActionList actions = probe.add(ActionList.class);
        APathfindingLogBlocks log = new APathfindingLogBlocks();
        log.index = APathfindingJumpAndHold.STANDING_JUMP;
        APathfindingJumpAndHold jump = new APathfindingJumpAndHold();
        jump.index = APathfindingJumpAndHold.STANDING_JUMP;
        actions.addToEnd(log);
        actions.addToEnd(jump);
        engine.addEntity(probe);
        long id = probe.getId();
        engine.update(Main.timeStep);
        position.pos.set(24, 14);
        engine.update(Main.timeStep);
        position.pos.set(28, 2);// below the start: the probe is over
        engine.update(Main.timeStep);
        engine.update(Main.timeStep);
        assertNull(engine.getEntity(id), "the probe removed itself");
        updater.setJumpPaths();
        assertEquals(before + 1, updater.jumpTableCount(), "the measured jump was registered when the probe ended");

        // The same probe removed by someone else (the character screen closing) is not a measurement.
        PooledEntity cut = engine.createEntity();
        cut.add(Position.class).pos.set(20, 10);
        cut.add(Body.class);
        cut.add(Control.class);
        ActionList cutActions = cut.add(ActionList.class);
        APathfindingLogBlocks cutLog = new APathfindingLogBlocks();
        cutLog.index = APathfindingJumpAndHold.DELAYED_REVERSE_JUMP;
        cutActions.addToEnd(cutLog);
        engine.addEntity(cut);
        engine.update(Main.timeStep);
        engine.removeEntity(cut);
        updater.setJumpPaths();
        assertEquals(before + 1, updater.jumpTableCount());
    }

    // --- memory ---

    @Test
    void aFullSurfaceWindowStaysWithinTheNodePool() {
        SurfaceGenerator generator = new SurfaceGenerator(SEED);
        world.restoreSpace(Space.surface(), false, 0, 0);
        int fx = SurfaceGenerator.spawnColumn(), fy = 6;
        int chunks = 0;
        // The load box: +-2 x +-1 around the spawn chunk, real generated terrain.
        for (int cx = fx - OverworldSystem.LOAD_RADIUS_X; cx <= fx + OverworldSystem.LOAD_RADIUS_X; cx++) {
            for (int cy = fy - OverworldSystem.LOAD_RADIUS_Y; cy <= fy + OverworldSystem.LOAD_RADIUS_Y; cy++) {
                Map map = world.obtainChunk();
                map.offset.set(cx * map.width, cy * map.height);
                generator.generate(cx, cy, map.tiles, map.backTiles, new ArrayList<>());
                world.onFinishedMap(cx, cy, map);
                world.onChunkEntitiesReady(cx, cy);
                chunks++;
            }
        }
        long start = System.nanoTime();
        build();
        long millis = (System.nanoTime() - start) / 1000000;
        int connections = graph.countConnections();
        int withConnections = 0;
        for (int cx = fx - 2; cx <= fx + 2; cx++) {
            for (int x = cx * CELL; x < (cx + 1) * CELL; x++) {
                for (int y = (fy - 1) * CELL; y < (fy + 2) * CELL; y++) {
                    PathNode n = graph.getNode(x, y);
                    if (n != null && n.connections != null) withConnections++;
                }
            }
        }
        System.out.println("path window: " + chunks + " chunks, " + graph.allocatedSlots() + " slots, "
                + withConnections + " nodes with connections, " + connections + " connections, built in " + millis + " ms");
        assertEquals(chunks, graph.activeCells());
        assertTrue(connections > 0);

        // A walk along real terrain across the chunk border at x = 4224.
        int ax = 4200, bx = 4250;
        int ay = topOpen(ax), by = topOpen(bx);
        PooledEntity e = walker(ax + .5f, ay + .5f);
        PathResult result = requestPath(e, bx, by);
        System.out.println("surface path " + ax + "," + ay + " -> " + bx + "," + by + ": "
                + (result == null ? "none" : result.path.getCount() + " connections"));
    }

    /** First open tile above the ground of a world column, in the generated window. */
    private int topOpen(int x) {
        for (int y = 7 * CELL + CELL - 1; y > 0; y--) {
            if (world.getBlock(x, y) != 0 && world.getBlock(x, y + 1) == 0) return y + 1;
        }
        return 0;
    }
}
