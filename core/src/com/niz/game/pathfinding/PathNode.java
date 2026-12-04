package com.niz.game.pathfinding;

import com.badlogic.gdx.ai.pfa.Connection;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pools;

/**
 * A tile of the path graph. {@code x}/{@code y} are <b>world</b> coordinates, rewritten when the graph slot the node
 * lives in is given to another cell; {@code index} is fixed for the node's lifetime. {@link #connections} is null until
 * the node gets its first connection: most underground nodes are solid and never do.
 */
public class PathNode {

	public int x;
	public int y;
	public final int index;
	public Array<Connection<PathNode>> connections;
	public boolean hasFloor;

	public PathNode(int index) {
		this.index = index;
	}

	/** A detached copy of a node's position (no connections), for path results that must outlive graph changes. */
	public static PathNode snapshot(PathNode node) {
		PathNode copy = new PathNode(node.index);
		copy.x = node.x;
		copy.y = node.y;
		copy.hasFloor = node.hasFloor;
		return copy;
	}

	public void addConnection(Connection<PathNode> connection) {
		if (connections == null) connections = new Array<Connection<PathNode>>(true, 2);
		connections.add(connection);
	}

	/** Returns every connection to the pool and empties the list. */
	public void clearConnections() {
		if (connections == null) return;
		for (int i = 0; i < connections.size; i++) Pools.free(connections.get(i));
		connections.clear();
	}

	/** Drops the (empty) list again so that solid and isolated nodes do not carry one. */
	public void trimConnections() {
		if (connections != null && connections.size == 0) connections = null;
	}

	/**
	 * Frees the connections whose target lies in the world rectangle {@code [x0, x1) x [y0, y1)}.
	 * @return how many were removed
	 */
	public int removeConnectionsInto(int x0, int y0, int x1, int y1) {
		if (connections == null) return 0;
		int removed = 0;
		for (int i = connections.size - 1; i >= 0; i--) {
			PathNode to = connections.get(i).getToNode();
			if (to.x >= x0 && to.x < x1 && to.y >= y0 && to.y < y1) {
				Pools.free(connections.removeIndex(i));
				removed++;
			}
		}
		if (connections.size == 0) connections = null;
		return removed;
	}

	public String toString(){
		return "x:"+x+" y:"+y+" index:"+index + (hasFloor?"hasFloor":""); 
	}

}
