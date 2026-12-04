package com.niz.world.mapgen;

/**
 * Deterministic seed derivation for generated spaces. A dungeon level is a pure function of the world seed, the dungeon
 * id and the level, so it comes out identical however often (and wherever) it is generated.
 */
public final class Seeds {
	private Seeds() {}

	/** splitmix64 finaliser: a good 64-bit bit mixer. */
	public static long splitmix64(long z) {
		z += 0x9E3779B97F4A7C15L;
		z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
		z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
		return z ^ (z >>> 31);
	}

	/** Mixes two values into one seed. Not symmetric: {@code mix(a, b) != mix(b, a)}. */
	public static long mix(long a, long b) {
		return splitmix64(splitmix64(a) ^ (b + 0x632BE59BD9B4E019L));
	}

	public static long dungeonSeed(long worldSeed, int dungeonId) {
		return mix(worldSeed, dungeonId);
	}

	public static long levelSeed(long worldSeed, int dungeonId, int level) {
		return mix(dungeonSeed(worldSeed, dungeonId), level);
	}
}
