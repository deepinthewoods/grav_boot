package com.niz.world.map;

import com.badlogic.gdx.files.FileHandle;
import com.niz.world.blocks.Blocks;

/**
 * Describes the active space. The world is a set of separate spaces and only one is active at a time; coordinates in
 * different spaces are unrelated and always non-negative. Chunk {@code (cx, cy)} covers tiles
 * {@code [cx*chunkWidth, (cx+1)*chunkWidth) x [cy*chunkHeight, (cy+1)*chunkHeight)}.
 */
public final class Space {
	public enum Kind { MENU, SURFACE, DUNGEON }

	public static final int DUNGEON_CHUNK_SIZE = 256;
	public static final int SURFACE_CHUNK_SIZE = 128;
	public static final int SURFACE_CHUNKS_X = 64, SURFACE_CHUNKS_Y = 8;

	/** Height base used by {@link OverworldSystem#getHeight} in the menu and dungeons (today's formula). */
	public static final float DUNGEON_BASE = 220f;
	public static final float SURFACE_BASE = 800f;

	public final Kind kind;
	/** Only meaningful for {@link Kind#DUNGEON}. */
	public final int dungeonId;
	/** Dungeon level. Also the parallax start layer and the noise row used for heights. 0 elsewhere. */
	public final int level;
	public final int chunkWidth, chunkHeight;
	/** Bounds in chunks. */
	public final int chunksX, chunksY;
	/** Block value reported outside the bounds or in an unloaded chunk. */
	public final int outsideBlock;
	public final float heightBase;

	private Space(Kind kind, int dungeonId, int level, int chunkWidth, int chunkHeight, int chunksX, int chunksY,
			int outsideBlock, float heightBase) {
		this.kind = kind;
		this.dungeonId = dungeonId;
		this.level = level;
		this.chunkWidth = chunkWidth;
		this.chunkHeight = chunkHeight;
		this.chunksX = chunksX;
		this.chunksY = chunksY;
		this.outsideBlock = outsideBlock;
		this.heightBase = heightBase;
	}

	/** The character-select stone box: one 256x256 chunk at the origin, never saved. */
	public static Space menu() {
		return new Space(Kind.MENU, 0, 0, DUNGEON_CHUNK_SIZE, DUNGEON_CHUNK_SIZE, 1, 1, 0, DUNGEON_BASE);
	}

	/** The streamed surface: 64x8 chunks of 128x128 tiles. Solid stone outside. */
	public static Space surface() {
		return new Space(Kind.SURFACE, 0, 0, SURFACE_CHUNK_SIZE, SURFACE_CHUNK_SIZE, SURFACE_CHUNKS_X,
				SURFACE_CHUNKS_Y, Blocks.STONE, SURFACE_BASE);
	}

	/** One generated level of one dungeon: a single 256x256 chunk at the origin. */
	public static Space dungeon(int dungeonId, int level) {
		return new Space(Kind.DUNGEON, dungeonId, level, DUNGEON_CHUNK_SIZE, DUNGEON_CHUNK_SIZE, 1, 1, 0,
				DUNGEON_BASE);
	}

	/**
	 * Folder of this space inside the world folder: {@code surface/} or {@code dungeon_<id>/level_<z>/}. The menu space is
	 * never saved and has none.
	 */
	public FileHandle folder(FileHandle worldFolder) {
		switch (kind) {
			case SURFACE: return worldFolder.child("surface");
			case DUNGEON: return worldFolder.child("dungeon_" + dungeonId).child("level_" + level);
			default: throw new IllegalStateException("The " + kind + " space is never saved");
		}
	}

	/** The one place that names chunk files: {@code <space folder>/c_<cx>_<cy>.<ext>} ({@code ext} is "map" or "ent"). */
	public FileHandle chunkFile(FileHandle worldFolder, int cx, int cy, String ext) {
		return folder(worldFolder).child("c_" + cx + "_" + cy + "." + ext);
	}

	/** The space of a given kind; the menu space has no dungeon id or level. */
	public static Space of(Kind kind, int dungeonId, int level) {
		switch (kind) {
			case SURFACE: return surface();
			case DUNGEON: return dungeon(dungeonId, level);
			default: return menu();
		}
	}

	public int widthTiles() { return chunksX * chunkWidth; }

	public int heightTiles() { return chunksY * chunkHeight; }

	public boolean inBounds(int cx, int cy) {
		return cx >= 0 && cy >= 0 && cx < chunksX && cy < chunksY;
	}

	/** True when {@code other} is the same kind, dungeon and level. */
	public boolean sameAs(Space other) {
		return other != null && kind == other.kind && dungeonId == other.dungeonId && level == other.level;
	}

	@Override
	public String toString() {
		return kind == Kind.DUNGEON ? "DUNGEON(" + dungeonId + "," + level + ")" : kind.toString();
	}
}
