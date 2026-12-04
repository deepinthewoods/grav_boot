package com.niz;

import com.niz.util.SimplexNoise;
import com.niz.world.blocks.Blocks;
import com.niz.world.map.Map;
import com.niz.world.map.Space;
import com.niz.world.mapgen.SurfaceGenerator;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** The surface generator is a pure function of (world seed, cx, cy): no engine needed. */
class SurfaceGeneratorTest {
    private static final int SEED = 4242;
    private static final int SIZE = Space.SURFACE_CHUNK_SIZE;

    /** One generated chunk column: all eight chunks stacked, indexed {@code [x][y]} in world coordinates of the column. */
    private static final class Column {
        final int[][] tiles = new int[SIZE][SIZE * Space.SURFACE_CHUNKS_Y];
        final int[][] back = new int[SIZE][SIZE * Space.SURFACE_CHUNKS_Y];
        final List<SurfaceGenerator.Spawn> spawns = new ArrayList<>();

        Column(SurfaceGenerator generator, int cx) {
            int[] t = new int[SIZE * SIZE], b = new int[SIZE * SIZE];
            for (int cy = 0; cy < Space.SURFACE_CHUNKS_Y; cy++) {
                generator.generate(cx, cy, t, b, spawns);
                for (int lx = 0; lx < SIZE; lx++) {
                    for (int ly = 0; ly < SIZE; ly++) {
                        tiles[lx][cy * SIZE + ly] = t[ly + lx * SIZE];
                        back[lx][cy * SIZE + ly] = b[ly + lx * SIZE];
                    }
                }
            }
        }
    }

    @Test
    void sameSeedAndChunkGiveIdenticalTilesDifferentSeedsDiffer() {
        int[] a = new int[SIZE * SIZE], ab = new int[SIZE * SIZE], b = new int[SIZE * SIZE], bb = new int[SIZE * SIZE];
        List<SurfaceGenerator.Spawn> spawnsA = new ArrayList<>(), spawnsB = new ArrayList<>();
        // Two generator instances, as a restart would have: nothing may depend on state outside (seed, cx, cy).
        new SurfaceGenerator(SEED).generate(20, 6, a, ab, spawnsA);
        new SurfaceGenerator(SEED).generate(20, 6, b, bb, spawnsB);
        assertArrayEquals(a, b);
        assertArrayEquals(ab, bb);
        assertEquals(spawnsA.toString(), spawnsB.toString());

        // Generating other chunks in between changes nothing either.
        SurfaceGenerator generator = new SurfaceGenerator(SEED);
        generator.generate(21, 6, new int[SIZE * SIZE], new int[SIZE * SIZE], new ArrayList<>());
        int[] c = new int[SIZE * SIZE], cb = new int[SIZE * SIZE];
        generator.generate(20, 6, c, cb, new ArrayList<>());
        assertArrayEquals(a, c);

        int[] other = new int[SIZE * SIZE], otherBack = new int[SIZE * SIZE];
        new SurfaceGenerator(SEED + 1).generate(20, 6, other, otherBack, new ArrayList<>());
        assertFalse(java.util.Arrays.equals(a, other), "a different world seed gives different terrain");
    }

    @Test
    void terrainFollowsTheHeightFunction() {
        SurfaceGenerator generator = new SurfaceGenerator(SEED);
        // The world's heightmap noise is seeded from the bare world seed (OverworldSystem.simplexNoise).
        SimplexNoise worldNoise = new SimplexNoise(SEED);
        for (int cx : new int[] {1, 12, 32, 33, 50, 62}) {
            Column column = new Column(generator, cx);
            int grass = 0, checked = 0;
            for (int lx = 0; lx < SIZE; lx++) {
                int x = cx * SIZE + lx;
                int top = generator.columnTop(x);
                int natural = (int) SurfaceGenerator.height(worldNoise, x, 0, 1f);
                assertEquals(natural, generator.naturalTop(x));
                boolean platform = top != natural;
                if (platform) continue;
                checked++;
                for (int y = top + 1; y < column.tiles[lx].length; y++) {
                    assertEquals(Blocks.AIR, column.tiles[lx][y], "air above the terrain at " + x + "," + y);
                    assertEquals(0, column.back[lx][y], "nothing behind open sky at " + x + "," + y);
                }
                int surface = column.tiles[lx][top];
                if (surface != Blocks.AIR) {
                    // Grass on top, the highest solid tile of the column; a cave mouth may open it.
                    assertEquals(Blocks.GRASS >> Map.ID_BITS, (surface & Map.ID_MASK) >> Map.ID_BITS);
                    grass++;
                }
                assertNotEquals(0, column.back[lx][top], "back wall behind the surface tile");
            }
            assertTrue(grass > checked * .8, "most columns have an intact surface: " + grass + "/" + checked);
        }
    }

    @Test
    void materialsGoGrassDirtStone() {
        SurfaceGenerator generator = new SurfaceGenerator(SEED);
        Column column = new Column(generator, 32);
        int lx = 64;
        int x = 32 * SIZE + lx;
        int top = generator.columnTop(x);
        assertEquals(Blocks.GRASS >> Map.ID_BITS, (column.tiles[lx][top] & Map.ID_MASK) >> Map.ID_BITS);
        int dirt = 0;
        for (int y = top - 1; y >= 0 && ((column.tiles[lx][y] & Map.ID_MASK) >> Map.ID_BITS) == Blocks.DIRT >> Map.ID_BITS; y--) dirt++;
        assertTrue(dirt >= 3 && dirt <= 6, "3 to 6 dirt tiles under the grass: " + dirt);
        int deep = top - 40;
        assertTrue(deep > 0);
        int id = (column.tiles[lx][deep] & Map.ID_MASK) >> Map.ID_BITS;
        assertTrue(id == Blocks.STONE >> Map.ID_BITS || id == 0, "stone (or a cave) deep down");
    }

    @Test
    void bedrockAtTheBottomAndTheSides() {
        SurfaceGenerator generator = new SurfaceGenerator(SEED);
        for (int cx : new int[] {0, 31, Space.SURFACE_CHUNKS_X - 1}) {
            Column column = new Column(generator, cx);
            for (int lx = 0; lx < SIZE; lx++) {
                for (int y = 0; y < SurfaceGenerator.BEDROCK_ROWS; y++) {
                    assertNotEquals(0, column.tiles[lx][y] & Map.ID_MASK, "solid floor at " + (cx * SIZE + lx) + "," + y);
                }
            }
        }
        Column left = new Column(generator, 0), right = new Column(generator, Space.SURFACE_CHUNKS_X - 1);
        for (int i = 0; i < SurfaceGenerator.BEDROCK_COLUMNS; i++) {
            for (int y = 0; y < left.tiles[i].length; y++) {
                assertNotEquals(0, left.tiles[i][y] & Map.ID_MASK);
                assertNotEquals(0, right.tiles[SIZE - 1 - i][y] & Map.ID_MASK);
            }
        }
    }

    @Test
    void cavesExistButTheCrustIsIntact() {
        SurfaceGenerator generator = new SurfaceGenerator(SEED);
        int air = 0, solid = 0, crustHoles = 0, crustTiles = 0;
        for (int cx = 6; cx < 58; cx += 3) {
            Column column = new Column(generator, cx);
            for (int lx = 0; lx < SIZE; lx++) {
                int top = generator.columnTop(cx * SIZE + lx);
                for (int y = SurfaceGenerator.BEDROCK_ROWS; y <= top; y++) {
                    boolean open = (column.tiles[lx][y] & Map.ID_MASK) == 0;
                    if (top - y < SurfaceGenerator.CRUST) {
                        crustTiles++;
                        if (open) crustHoles++;
                    } else if (open) air++;
                    else solid++;
                }
            }
        }
        double caveShare = air / (double) (air + solid);
        assertTrue(caveShare > .05 && caveShare < .4, "caves take a sensible share of the underground: " + caveShare);
        assertTrue(crustHoles < crustTiles * .05, "the crust is mostly closed: " + crustHoles + "/" + crustTiles);
    }

    @Test
    void spawnColumnAlwaysHasExactlyOneEntrance() {
        for (int seed : new int[] {SEED, 1, 77, 123456}) {
            SurfaceGenerator generator = new SurfaceGenerator(seed);
            int spawnColumn = SurfaceGenerator.spawnColumn();
            Column column = new Column(generator, spawnColumn);
            assertEquals(1, column.spawns.size(), "seed " + seed);
            SurfaceGenerator.Spawn spawn = column.spawns.get(0);
            assertEquals(SurfaceGenerator.SpawnKind.ENTER_DUNGEON, spawn.kind);
            assertEquals(spawnColumn, spawn.param, "the dungeon id is the chunk column");
            assertEquals(SurfaceGenerator.spawnX() + SurfaceGenerator.SPAWN_ENTRANCE_OFFSET + .5f, spawn.x, 0f);
            // The door stands two tiles over the platform, which is flat and five wide.
            int ex = (int) spawn.x;
            int top = generator.columnTop(ex);
            assertEquals(top + 2, spawn.y, 0f);
            for (int dx = -2; dx <= 2; dx++) {
                assertEquals(top, generator.columnTop(ex + dx), "flat platform");
                int lx = ex + dx - spawnColumn * SIZE;
                assertNotEquals(0, column.tiles[lx][top] & Map.ID_MASK, "solid platform");
                for (int y = top + 1; y <= top + 8; y++) assertEquals(0, column.tiles[lx][y] & Map.ID_MASK, "headroom");
            }
        }
    }

    @Test
    void aboutOneColumnInThreeHasAnEntranceAndItsRecordIsInTheRightChunk() {
        SurfaceGenerator generator = new SurfaceGenerator(SEED);
        int withEntrance = 0;
        for (int cx = 0; cx < Space.SURFACE_CHUNKS_X; cx++) {
            List<SurfaceGenerator.Spawn> spawns = new ArrayList<>();
            int[] t = new int[SIZE * SIZE], b = new int[SIZE * SIZE];
            for (int cy = 0; cy < Space.SURFACE_CHUNKS_Y; cy++) {
                int before = spawns.size();
                generator.generate(cx, cy, t, b, spawns);
                if (spawns.size() > before) {
                    assertEquals(cy, (int) spawns.get(before).y / SIZE, "only the chunk holding the door emits it");
                    assertEquals(cy, generator.entranceChunkY(cx));
                }
            }
            assertEquals(generator.hasEntrance(cx) ? 1 : 0, spawns.size(), "column " + cx);
            if (spawns.isEmpty()) continue;
            withEntrance++;
            SurfaceGenerator.Spawn spawn = spawns.get(0);
            assertEquals(cx, spawn.param);
            assertTrue((int) spawn.x / SIZE == cx, "the platform stays inside its column");
            assertEquals(generator.entranceX(cx) + .5f, spawn.x, 0f);
        }
        assertTrue(withEntrance >= 12 && withEntrance <= 32, "about a third of 64 columns: " + withEntrance);
        assertTrue(generator.hasEntrance(SurfaceGenerator.spawnColumn()));
        assertFalse(generator.hasEntrance(-1));
        assertFalse(generator.hasEntrance(Space.SURFACE_CHUNKS_X));
    }

    @Test
    void entrancesDifferBetweenSeeds() {
        List<Integer> a = new ArrayList<>(), b = new ArrayList<>();
        SurfaceGenerator ga = new SurfaceGenerator(SEED), gb = new SurfaceGenerator(SEED + 1);
        for (int cx = 0; cx < Space.SURFACE_CHUNKS_X; cx++) {
            if (ga.hasEntrance(cx)) a.add(cx);
            if (gb.hasEntrance(cx)) b.add(cx);
        }
        assertNotEquals(a, b);
    }
}
