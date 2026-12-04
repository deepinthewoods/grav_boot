package com.niz.game.pathfinding;

import com.badlogic.gdx.ai.pfa.Connection;
import com.badlogic.gdx.ai.pfa.indexed.IndexedGraph;
import com.badlogic.gdx.utils.Array;
import com.niz.world.map.Map;

/**
 * The path graph of what is loaded: a fixed pool of {@link #SLOTS} slots, one per {@link #CELL}x{@link #CELL} world cell.
 * A cell {@code (cx, cy)} lives in slot {@code (cx mod SX) + (cy mod SY) * SX}; the node of a tile inside it has index
 * {@code slot * CELL^2 + lx + ly * CELL}, so {@link #getNodeCount()} never changes. Nodes carry <b>world</b>
 * coordinates, are created when their slot is first used and are reused for whatever cell takes the slot next.
 *
 * <p>Streaming never keeps two live cells in one slot: a focus point keeps the chunks within
 * {@code +-3 x +-2} cells (the unload radius, see {@code OverworldSystem}), which is 7x5 cells in an 8x6 pool. A map
 * that still outlives that (a chunk that was not ready to unload when the focus jumped) is simply evicted when another
 * cell takes its slot, which leaves that cell without paths but never corrupts the graph.
 *
 * <p>A map is activated when it is attached and released when it is detached. Both re-dirty the border strip of the cells
 * next to it (their nodes read blocks of the appearing or vanishing map), and releasing also removes the connections that
 * point into it immediately, since the node objects will be reused.
 */
public class PathGraph implements IndexedGraph<PathNode> {
	public static final int CELL_SHIFT = 7, CELL = 1 << CELL_SHIFT, CELL_MASK = CELL - 1;
	public static final int SX = 8, SY = 6, SLOTS = SX * SY;
	public static final int CELL_NODES = CELL * CELL;
	public static final int NODE_COUNT = SLOTS * CELL_NODES;

	private static final Array<Connection<PathNode>> NO_CONNECTIONS = new Array<Connection<PathNode>>(false, 0);

	/** Nodes of each slot, allocated when the slot is first activated. */
	private final PathNode[][] slotNodes = new PathNode[SLOTS][];
	/** The cell that owns each slot, or -1 when it is free. */
	private final int[] ownerCellX = new int[SLOTS], ownerCellY = new int[SLOTS];
	/** What attached the map that owns each slot (its entity), so that a stale removal cannot release a newer owner. */
	private final Object[] slotKey = new Object[SLOTS];
	/** The map that owns each slot, for dirtying its nodes. Its offset may be stale once the map is freed: bounds-checked. */
	private final Map[] slotMap = new Map[SLOTS];
	private int activeSlots;

	public PathGraph() {
		java.util.Arrays.fill(ownerCellX, -1);
		java.util.Arrays.fill(ownerCellY, -1);
	}

	public static int slotOf(int cx, int cy) {
		return (cx % SX + SX) % SX + ((cy % SY + SY) % SY) * SX;
	}

	@Override
	public Array<Connection<PathNode>> getConnections(PathNode fromNode) {
		return fromNode.connections == null ? NO_CONNECTIONS : fromNode.connections;
	}

	@Override
	public int getIndex(PathNode node) {
		return node.index;
	}

	@Override
	public int getNodeCount() {
		return NODE_COUNT;
	}

	/** The node of a world tile, or null when no loaded map owns the cell it is in. */
	public PathNode getNode(int x, int y){
		if (x < 0 || y < 0) return null;
		int cx = x >> CELL_SHIFT, cy = y >> CELL_SHIFT;
		int slot = slotOf(cx, cy);
		if (ownerCellX[slot] != cx || ownerCellY[slot] != cy) return null;
		return slotNodes[slot][(x & CELL_MASK) + (y & CELL_MASK) * CELL];
	}

	/** True when a map currently owns the cell. */
	public boolean isActive(int cx, int cy) {
		if (cx < 0 || cy < 0) return false;
		int slot = slotOf(cx, cy);
		return ownerCellX[slot] == cx && ownerCellY[slot] == cy;
	}

	/** Number of cells that currently own a slot. */
	public int activeCells() {
		return activeSlots;
	}

	/** Number of slots whose nodes have been allocated (they stay allocated once used). */
	public int allocatedSlots() {
		int n = 0;
		for (int i = 0; i < SLOTS; i++) if (slotNodes[i] != null) n++;
		return n;
	}

	/** Visits every node of the active cells; for diagnostics and tests. */
	public int countConnections() {
		int total = 0;
		for (int slot = 0; slot < SLOTS; slot++) {
			if (ownerCellX[slot] < 0) continue;
			PathNode[] nodes = slotNodes[slot];
			for (int i = 0; i < CELL_NODES; i++) if (nodes[i].connections != null) total += nodes[i].connections.size;
		}
		return total;
	}

	/** True when a map of this size and position can be covered by cells. */
	public static boolean fits(Map map) {
		int ox = (int) map.offset.x, oy = (int) map.offset.y;
		return ox >= 0 && oy >= 0 && (ox & CELL_MASK) == 0 && (oy & CELL_MASK) == 0 && map.width > 0 && map.height > 0
				&& (map.width & CELL_MASK) == 0 && (map.height & CELL_MASK) == 0;
	}

	/**
	 * Gives the cells of an attached map their slots, marks every node of the map dirty and re-dirties the border strips of
	 * the already active neighbours. A map that does not fit the cell grid gets no nodes (and so no paths).
	 * @param key identifies the attachment, to match {@link #release}
	 * @return true if the map was activated
	 */
	public boolean activate(Object key, Map map, PathReach reach) {
		if (!fits(map)) return false;
		int ox = (int) map.offset.x, oy = (int) map.offset.y;
		int cx0 = ox >> CELL_SHIFT, cy0 = oy >> CELL_SHIFT;
		int cx1 = cx0 + (map.width >> CELL_SHIFT), cy1 = cy0 + (map.height >> CELL_SHIFT);
		for (int cx = cx0; cx < cx1; cx++) {
			for (int cy = cy0; cy < cy1; cy++) {
				int slot = slotOf(cx, cy);
				if (ownerCellX[slot] >= 0) releaseSlot(slot, reach);// a stale map still holds it: evict
				claim(slot, cx, cy, key, map);
			}
		}
		for (int i = 0, n = map.width * map.height; i < n; i++) map.dirtyPath.set(i);
		touchNeighbourCells(key, ox, oy, ox + map.width, oy + map.height, reach, false);
		return true;
	}

	/**
	 * Takes back the slots of a detached map: removes the connections of the neighbouring cells that point into it
	 * (immediately, since its node objects get reused), re-dirties those neighbours' border strips and frees the map's
	 * own connections.
	 */
	public void release(Object key, PathReach reach) {
		// Strip every cell of the map before clearing any, so that a cell next to a cell of the same map is not rebuilt for
		// nothing: the strip step skips slots of this key.
		for (int slot = 0; slot < SLOTS; slot++) {
			if (ownerCellX[slot] >= 0 && slotKey[slot] == key) stripNeighbours(slot, key, reach);
		}
		for (int slot = 0; slot < SLOTS; slot++) {
			if (ownerCellX[slot] >= 0 && slotKey[slot] == key) clear(slot);
		}
	}

	private void releaseSlot(int slot, PathReach reach) {
		stripNeighbours(slot, slotKey[slot], reach);
		clear(slot);
	}

	private void claim(int slot, int cx, int cy, Object key, Map map) {
		PathNode[] nodes = slotNodes[slot];
		if (nodes == null) {
			nodes = slotNodes[slot] = new PathNode[CELL_NODES];
			int base = slot * CELL_NODES;
			for (int i = 0; i < CELL_NODES; i++) nodes[i] = new PathNode(base + i);
		}
		int wx = cx << CELL_SHIFT, wy = cy << CELL_SHIFT;
		for (int i = 0; i < CELL_NODES; i++) {
			PathNode node = nodes[i];
			node.x = wx + (i & CELL_MASK);
			node.y = wy + (i >> CELL_SHIFT);
			node.hasFloor = false;
		}
		ownerCellX[slot] = cx;
		ownerCellY[slot] = cy;
		slotKey[slot] = key;
		slotMap[slot] = map;
		activeSlots++;
	}

	private void clear(int slot) {
		PathNode[] nodes = slotNodes[slot];
		for (int i = 0; i < CELL_NODES; i++) {
			PathNode node = nodes[i];
			node.clearConnections();
			node.connections = null;
			node.hasFloor = false;
		}
		ownerCellX[slot] = -1;
		ownerCellY[slot] = -1;
		slotKey[slot] = null;
		slotMap[slot] = null;
		activeSlots--;
	}

	private void stripNeighbours(int slot, Object key, PathReach reach) {
		int x0 = ownerCellX[slot] << CELL_SHIFT, y0 = ownerCellY[slot] << CELL_SHIFT;
		touchNeighbourCells(key, x0, y0, x0 + CELL, y0 + CELL, reach, true);
	}

	/**
	 * For every active cell not owned by {@code ownerKey}: marks dirty the nodes whose blocks include the rectangle
	 * {@code [x0, x1) x [y0, y1)}, and, when {@code strip}, first removes their connections into the rectangle.
	 */
	private void touchNeighbourCells(Object ownerKey, int x0, int y0, int x1, int y1, PathReach reach, boolean strip) {
		int ex0 = x0 - reach.x, ex1 = x1 + reach.x, ey0 = y0 - reach.up, ey1 = y1 + reach.down;
		for (int slot = 0; slot < SLOTS; slot++) {
			if (ownerCellX[slot] < 0 || (ownerKey != null && slotKey[slot] == ownerKey)) continue;
			int cx0 = ownerCellX[slot] << CELL_SHIFT, cy0 = ownerCellY[slot] << CELL_SHIFT;
			int ax0 = Math.max(ex0, cx0), ax1 = Math.min(ex1, cx0 + CELL);
			int ay0 = Math.max(ey0, cy0), ay1 = Math.min(ey1, cy0 + CELL);
			if (ax0 >= ax1 || ay0 >= ay1) continue;
			PathNode[] nodes = slotNodes[slot];
			Map map = slotMap[slot];
			int mx = (int) map.offset.x, my = (int) map.offset.y;
			for (int y = ay0; y < ay1; y++) {
				for (int x = ax0; x < ax1; x++) {
					if (strip) nodes[(x & CELL_MASK) + (y & CELL_MASK) * CELL].removeConnectionsInto(x0, y0, x1, y1);
					int lx = x - mx, ly = y - my;
					if (lx >= 0 && ly >= 0 && lx < map.width && ly < map.height) map.dirtyPath.set(lx + ly * map.width);
				}
			}
		}
	}
}
