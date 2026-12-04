package com.niz.world.map;

/**
 * Where a traveller appears in the destination space: at a {@code LevelEntrance} with a given index, or at an explicit
 * world position.
 */
public final class Arrival {
	/** Index of the top arrival point of a dungeon level (where {@code LEVEL_DOWN} and {@code ENTER_DUNGEON} lead). */
	public static final int TOP = 0;
	/** Index of the bottom arrival point of a dungeon level, next to its {@code LEVEL_DOWN} door ({@code LEVEL_UP} leads here). */
	public static final int BOTTOM = 1;

	public final boolean hasTarget;
	public final int index;
	public final float x, y;

	private Arrival(boolean hasTarget, int index, float x, float y) {
		this.hasTarget = hasTarget;
		this.index = index;
		this.x = x;
		this.y = y;
	}

	/** At the level entrance with this index (falls back to index 0 when there is none). */
	public static Arrival index(int index) {
		return new Arrival(false, index, 0f, 0f);
	}

	/** At an explicit world position of the destination space. */
	public static Arrival at(float x, float y) {
		return new Arrival(true, 0, x, y);
	}

	@Override
	public String toString() {
		return hasTarget ? "Arrival(" + x + "," + y + ")" : "Arrival(index " + index + ")";
	}
}
