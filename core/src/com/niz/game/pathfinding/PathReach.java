package com.niz.game.pathfinding;

/**
 * How far a block can influence the path graph, measured from the jump tables. A node at {@code (x, y)} is built from the
 * blocks in {@code [x - x, x + x] x [y - down, y + up]}, so a block edit at {@code (bx, by)} (or a chunk appearing or
 * disappearing) invalidates the nodes in {@code [bx - x, bx + x] x [by - up, by + down]}. All values are already padded.
 */
public final class PathReach {
	/** Before the jump tables exist only runs, falls and the +-3 runway reads count. */
	public static final int DEFAULT_X = 3, DEFAULT_UP = 1, DEFAULT_DOWN = 1;

	/** Horizontal margin: the widest jump reach plus the runway reads (+3). */
	public int x = DEFAULT_X;
	/** Vertical margin above a node: the highest jump arc plus the headroom block read above its end. */
	public int up = DEFAULT_UP;
	/** Vertical margin below a node: the deepest jump arc, at least the floor block under the node. */
	public int down = DEFAULT_DOWN;

	/** Sets the margins from the largest offsets found in the jump tables. */
	public void set(int maxDx, int maxUp, int maxDown) {
		x = Math.max(0, maxDx) + 3;
		up = Math.max(0, maxUp) + 1;
		down = Math.max(1, maxDown);
	}

	public void reset() {
		x = DEFAULT_X;
		up = DEFAULT_UP;
		down = DEFAULT_DOWN;
	}
}
