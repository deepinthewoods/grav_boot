package com.niz.world.mapgen;

import java.util.List;

import com.niz.util.SimplexNoise;
import com.niz.world.blocks.Blocks;
import com.niz.world.map.Space;

/**
 * The surface overworld: a pure function of {@code (worldSeed, cx, cy)}. It owns its noise fields (one
 * {@link SimplexNoise} each, seeded from the world seed) and reads nothing else: no engine, no
 * {@code MathUtils.random}, no globals. {@link SimplexNoise#noise(float, float)} only reads its permutation table, so
 * one generator may be used from several threads at once.
 *
 * <h3>Terrain</h3>
 * The terrain height is {@link #height}, the same function {@code OverworldSystem.getHeight} uses for the surface space
 * (and so the parallax). The surface tile of column {@code x} is {@code (int) height(x, 0, 1)} ({@link #naturalTop}):
 * a {@link Blocks#GRASS} tile, with air above, then 3 to 6 {@link Blocks#DIRT} tiles, then {@link Blocks#STONE}.
 * Only two things deviate from that line: cave mouths, which may carve the top tiles open, and the flattened platform
 * under a dungeon entrance ({@link #columnTop}).
 *
 * <h3>Caves</h3>
 * Worm tunnels ({@code |n| < t}, wider with depth) and caverns ({@code n > c}, more likely with depth), both 2D simplex.
 * The {@link #CRUST} tiles under the surface stay solid except at the columns where the mouth noise is high. The bottom
 * {@link #BEDROCK_ROWS} rows and the {@link #BEDROCK_COLUMNS} outermost columns on each side are solid stone (there is
 * no unbreakable block type).
 *
 * <h3>Dungeon entrances</h3>
 * A chunk column {@code cx} has at most one entrance, decided by {@code Seeds.mix(worldSeed, cx)} (about one column in
 * three; the spawn column always has one, {@link #SPAWN_ENTRANCE_OFFSET} tiles from the spawn point). Its dungeon id is
 * {@code cx}. The platform under it is {@link #PLATFORM_WIDTH} tiles wide, flat at the natural height of its middle
 * column. The chunk that contains the door's position emits the {@link Spawn} record.
 */
public final class SurfaceGenerator {
	/** Tiles under the surface that stay solid, except at cave mouths. */
	public static final int CRUST = 5;
	public static final int BEDROCK_ROWS = 3, BEDROCK_COLUMNS = 3;
	/** The entrance platform is this many tiles wide, centred on the door. */
	public static final int PLATFORM_WIDTH = 5;
	private static final int PLATFORM_HALF = PLATFORM_WIDTH / 2;
	/** The spawn point and every entrance stay clear of cave mouths this far (in tiles) either side. */
	private static final int MOUTH_FREE_RADIUS = 12;
	/** Tiles between the spawn x and the spawn column's entrance. */
	public static final int SPAWN_ENTRANCE_OFFSET = 6;
	/** One column in this many has an entrance (besides the spawn column). */
	private static final int ENTRANCE_ONE_IN = 3;
	/** Entrances keep this far (in tiles) from the sides of their chunk column. */
	private static final int ENTRANCE_MARGIN = 16;

	private static final float MOUTH_THRESHOLD = .55f;

	/** What a {@link Spawn} record creates once the chunk is attached. */
	public enum SpawnKind {
		/** A surface door into level 0 of dungeon {@link Spawn#param}. */
		ENTER_DUNGEON
	}

	/** A request for an entity, executed on the main thread when the chunk is attached. */
	public static final class Spawn {
		public final SpawnKind kind;
		public final float x, y;
		public final int param;

		Spawn(SpawnKind kind, float x, float y, int param) {
			this.kind = kind;
			this.x = x;
			this.y = y;
			this.param = param;
		}

		@Override
		public String toString() {
			return kind + "(" + x + "," + y + "," + param + ")";
		}
	}

	public final long worldSeed;
	private final SimplexNoise heightNoise, tunnelNoise, cavernNoise, mouthNoise, dirtNoise;
	private final int stoneStyle, dirtStyle;
	private final int worldWidth = Space.SURFACE_CHUNKS_X * Space.SURFACE_CHUNK_SIZE;

	public SurfaceGenerator(long worldSeed) {
		this.worldSeed = worldSeed;
		// The same noise the world uses for heights (OverworldSystem.simplexNoise): seeded from the bare world seed.
		heightNoise = new SimplexNoise(worldSeed);
		tunnelNoise = new SimplexNoise(Seeds.mix(worldSeed, 0x7011L));
		cavernNoise = new SimplexNoise(Seeds.mix(worldSeed, 0xCA7EL));
		mouthNoise = new SimplexNoise(Seeds.mix(worldSeed, 0x0007L));
		dirtNoise = new SimplexNoise(Seeds.mix(worldSeed, 0xD127L));
		stoneStyle = (int) ((Seeds.mix(worldSeed, 0x5701L) >>> 8) % 7);
		dirtStyle = (int) ((Seeds.mix(worldSeed, 0xD127L + 1) >>> 8) % 7);
	}

	/**
	 * Terrain height at {@code x} for parallax layer {@code z}, scaled by {@code factor}: the one implementation shared
	 * with {@code OverworldSystem.getHeight}. Pure.
	 */
	public static float height(SimplexNoise noise, int x, int z, float factor) {
		float px = x / factor;
		float h = noise.noise(px * (1f / 64f), z * (1f / 16f)) * 16f + 16f;
		// A second, larger-scale octave for broad hills and valleys.
		h += noise.noise(px * (1f / 512f), z * (1f / 16f) + 31.7f) * 96f;
		h += Space.SURFACE_BASE;
		return h * factor;
	}

	/** The surface tile row of column {@code x} before any flattening: {@code (int) height(x, 0, 1)}. */
	public static int naturalTop(SimplexNoise noise, int x) {
		return (int) height(noise, x, 0, 1f);
	}

	public int naturalTop(int x) {
		return naturalTop(heightNoise, x);
	}

	/** The surface tile row of column {@code x}: the natural height, except on an entrance platform. */
	public int columnTop(int x) {
		int cx = x / Space.SURFACE_CHUNK_SIZE;
		if (hasEntrance(cx)) {
			int ex = entranceX(cx);
			if (Math.abs(x - ex) <= PLATFORM_HALF) return naturalTop(ex);
		}
		return naturalTop(x);
	}

	/** The x the new game's player starts at: the middle of the middle chunk column. */
	public static int spawnX() {
		return (Space.SURFACE_CHUNKS_X / 2) * Space.SURFACE_CHUNK_SIZE + Space.SURFACE_CHUNK_SIZE / 2;
	}

	public static int spawnColumn() {
		return spawnX() / Space.SURFACE_CHUNK_SIZE;
	}

	public boolean hasEntrance(int cx) {
		if (cx < 0 || cx >= Space.SURFACE_CHUNKS_X) return false;
		if (cx == spawnColumn()) return true;
		return (Seeds.mix(worldSeed, cx) >>> 16) % ENTRANCE_ONE_IN == 0;
	}

	/** The x of the door of column {@code cx}'s entrance (the middle of its platform). Only meaningful if there is one. */
	public int entranceX(int cx) {
		if (cx == spawnColumn()) return spawnX() + SPAWN_ENTRANCE_OFFSET;
		int span = Space.SURFACE_CHUNK_SIZE - 2 * ENTRANCE_MARGIN;
		return cx * Space.SURFACE_CHUNK_SIZE + ENTRANCE_MARGIN + (int) ((Seeds.mix(worldSeed, cx) >>> 40) % span);
	}

	/** The chunk row that holds column {@code cx}'s entrance door, whose position is two tiles above the platform. */
	public int entranceChunkY(int cx) {
		return doorY(cx) / Space.SURFACE_CHUNK_SIZE;
	}

	private int doorY(int cx) {
		return naturalTop(entranceX(cx)) + 2;
	}

	/**
	 * Generates chunk {@code (cx, cy)} into {@code tiles} and {@code backTiles} (both {@code 128*128}, indexed
	 * {@code y + x * 128} like {@code Map}), and appends the chunk's spawn records to {@code spawns}.
	 */
	public void generate(int cx, int cy, int[] tiles, int[] backTiles, List<Spawn> spawns) {
		final int size = Space.SURFACE_CHUNK_SIZE;
		final int x0 = cx * size, y0 = cy * size;
		for (int lx = 0; lx < size; lx++) {
			final int wx = x0 + lx;
			final int base = lx * size;
			if (wx < BEDROCK_COLUMNS || wx >= worldWidth - BEDROCK_COLUMNS) {
				for (int ly = 0; ly < size; ly++) {
					tiles[base + ly] = tile(Blocks.STONE, stoneStyle, wx, y0 + ly, 1);
					backTiles[base + ly] = 0;
				}
				continue;
			}
			final int top = columnTop(wx);
			final int dirtDepth = 3 + clamp((int) ((dirtNoise.noise(wx * (1f / 20f), 3.7f) + 1f) * 1.5f), 0, 3);
			final boolean mouth = mouthAt(wx);
			for (int ly = 0; ly < size; ly++) {
				final int wy = y0 + ly;
				if (wy < BEDROCK_ROWS) {
					tiles[base + ly] = tile(Blocks.STONE, stoneStyle, wx, wy, 1);
					backTiles[base + ly] = tile(Blocks.STONE, stoneStyle, wx, wy, 2);
				} else if (wy > top) {
					tiles[base + ly] = Blocks.AIR;
					backTiles[base + ly] = Blocks.AIR;
				} else {
					final int depth = top - wy;
					final boolean dirt = depth <= dirtDepth;
					final boolean solid = (depth < CRUST && !mouth) || !carved(wx, wy, depth);
					if (!solid) tiles[base + ly] = Blocks.AIR;
					else if (depth == 0) tiles[base + ly] = tile(Blocks.GRASS, 0, wx, wy, 1);
					else if (dirt) tiles[base + ly] = tile(Blocks.DIRT, dirtStyle, wx, wy, 1);
					else tiles[base + ly] = tile(Blocks.STONE, stoneStyle, wx, wy, 1);
					backTiles[base + ly] = dirt ? tile(Blocks.DIRT, dirtStyle, wx, wy, 2)
							: tile(Blocks.STONE, stoneStyle, wx, wy, 2);
				}
			}
		}
		if (hasEntrance(cx) && entranceChunkY(cx) == cy) {
			spawns.add(new Spawn(SpawnKind.ENTER_DUNGEON, entranceX(cx) + .5f, doorY(cx), cx));
		}
	}

	/** True when the surface of column {@code x} may open into a cave (outside the spawn and entrance clear zones). */
	private boolean mouthAt(int x) {
		if (Math.abs(x - spawnX()) <= MOUTH_FREE_RADIUS) return false;
		int cx = x / Space.SURFACE_CHUNK_SIZE;
		if (hasEntrance(cx) && Math.abs(x - entranceX(cx)) <= MOUTH_FREE_RADIUS) return false;
		return mouthNoise.noise(x * (1f / 45f), 7.3f) > MOUTH_THRESHOLD;
	}

	/** Whether a tunnel or a cavern removes the tile at {@code (x, y)}, {@code depth} tiles under the surface. */
	private boolean carved(int x, int y, int depth) {
		float d = Math.min(1f, depth / 300f);
		float tunnelWidth = .03f + .035f * d;
		if (Math.abs(tunnelNoise.noise(x * (1f / 48f), y * (1f / 24f))) < tunnelWidth) return true;
		float cavernThreshold = .65f - .20f * d;
		return cavernNoise.noise(x * (1f / 110f), y * (1f / 80f)) > cavernThreshold;
	}

	/** A tile of {@code material} in one of the 7 colour styles, with one of 63 variants picked by position. */
	private static int tile(int material, int style, int x, int y, int salt) {
		long h = Seeds.splitmix64(((long) x << 32 ^ y) * 31 + salt);
		return material + 64 * style + (int) ((h >>> 1) % 63);
	}

	private static int clamp(int v, int lo, int hi) {
		return v < lo ? lo : v > hi ? hi : v;
	}
}
