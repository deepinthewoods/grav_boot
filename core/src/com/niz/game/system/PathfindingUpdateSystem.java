package com.niz.game.system;

import com.niz.world.map.MapSystem;

import java.util.Iterator;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntityListener;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.pathfinding.AStar;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.FloatArray;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.IntMap;
import com.badlogic.gdx.utils.IntMap.Entry;
import com.badlogic.gdx.utils.Pools;
import com.niz.world.blocks.BlockDefinition;
import com.niz.world.blocks.Blocks;
import com.niz.game.action.impl.APathfindingJumpAndHold;
import com.niz.game.pathfinding.FallPathConnection;
import com.niz.game.pathfinding.JumpPathConnection;
import com.niz.game.pathfinding.PathGraph;
import com.niz.game.pathfinding.PathNode;
import com.niz.game.pathfinding.PathReach;
import com.niz.game.pathfinding.RunPathConnection;
import com.niz.world.map.Map;

/**
 * Builds the path graph of the loaded maps in world coordinates. Maps hand their nodes to the {@link PathGraph} when they
 * are attached and take them back when they are detached (this system listens for the map entities); the nodes a map's
 * {@link Map#dirtyPath} bits name are rebuilt a few per frame, round-robin over the maps, from the blocks the world
 * lookup returns (a block of an unloaded chunk, or outside the space, is the space's outside block).
 */
public class PathfindingUpdateSystem extends EntitySystem implements EntityListener {
	
	private static final float RUN_COST = 0.0000001f;
	private static final String TAG = "path upd sys";
	/** Work units rebuilt per frame: a solid node costs 1, an open node with a floor (jump search) {@link #FLOOR_COST}. */
	public static final int FRAME_BUDGET = 3600;
	/** Units a map gets per turn, so that one chunk with a lot to do does not starve the others. */
	private static final int SLICE = 120;
	private static final int FLOOR_COST = 12, AIR_COST = 4;
	private ComponentMapper<Map> mapM;
	private ImmutableArray<Entity> entities;
	private PathfindingSystem pathSys;
	private MapSystem mapSystem;
	private PathReach reach;
	private int nextMap;
	IntMap<Array<GridPoint2>> b = new IntMap<Array<GridPoint2>>();
	IntMap<FloatArray> t = new IntMap<FloatArray>();
	
	/** The map the node being built belongs to: reads inside it skip the world lookup. */
	private int curX, curY, curW, curH;
	private int[] curTiles;
	

	Array<GridPoint2>[] jumpBlocks;// = new Array[PlatformerFactory.PATHFINDING_COUNT];
	FloatArray[] jumpTimes;// = new FloatArray[PlatformerFactory.PATHFINDING_COUNT];
	int[] jumpKeys;// = new int[PlatformerFactory.PATHFINDING_COUNT];
	private Family family;

	@Override
	public void addedToEngine(Engine engine) {
		mapSystem = engine.getSystem(MapSystem.class);
		reach = mapSystem.pathReach;
		super.addedToEngine(engine);
		pathSys = engine.getSystem(PathfindingSystem.class);
		mapM = ComponentMapper.getFor(Map.class);
		family = Family.one(Map.class).get();
		entities = engine.getEntitiesFor(family);
		engine.addEntityListener(family, this);
	}

	@Override
	public void removedFromEngine(Engine engine) {
		engine.removeEntityListener(this);
		super.removedFromEngine(engine);
	}

	/** A map was attached: it owns its cells' nodes now, all of them dirty. */
	@Override
	public void entityAdded(Entity e) {
		Map map = mapM.get(e);
		if (map != null) pathSys.graph.activate(e, map, reach);
	}

	/** A map was detached: its nodes go back to the pool and its neighbours forget the connections into it. */
	@Override
	public void entityRemoved(Entity e) {
		pathSys.graph.release(e, reach);
	}

	/** Number of jump tables in force (after {@link #setJumpPaths}); 0 until the character-select probes have measured. */
	public int jumpTableCount() {
		return jumpBlocks == null ? 0 : jumpBlocks.length;
	}

	/** True while some attached map has nodes to rebuild (and there are jump tables to build them with). */
	public boolean hasPendingWork() {
		if (jumpBlocks == null) return false;
		for (int i = 0; i < entities.size(); i++) {
			if (mapM.get(entities.get(i)).dirtyPath.nextSetBit(0) != -1) return true;
		}
		return false;
	}
	
	@Override
	public void update(float deltaTime) {
		// Nothing can be built before the character-select probes have measured the jumps (setJumpPaths).
		if (jumpBlocks == null) return;
		int n = entities.size();
		if (n == 0) return;
		int budget = FRAME_BUDGET;
		int idle = 0;
		int i = nextMap % n;
		while (budget > 0 && idle < n) {
			Map map = mapM.get(entities.get(i));
			int spent = map == null ? 0 : rebuild(map, Math.min(SLICE, budget));
			budget -= spent;
			idle = spent == 0 ? idle + 1 : 0;
			i = (i + 1) % n;
		}
		// Whoever was next in line goes first next frame.
		nextMap = i;
	}

	/** Rebuilds dirty nodes of one map until about {@code limit} units are spent. Returns the units spent. */
	private int rebuild(Map map, int limit) {
		int spent = 0;
		curX = (int) map.offset.x;
		curY = (int) map.offset.y;
		curW = map.width;
		curH = map.height;
		curTiles = map.tiles;
		while (spent < limit) {
			int index = map.dirtyPath.nextSetBit(0);
			if (index == -1) break;
			map.dirtyPath.clear(index);
			spent += makePath(curX + index % curW, curY + index / curW);
		}
		curTiles = null;
		return spent;
	}

	/** Block at a world tile: the map being built if it is inside it, else the world lookup. */
	private int block(int x, int y) {
		int lx = x - curX, ly = y - curY;
		if (lx >= 0 && ly >= 0 && lx < curW && ly < curH) return curTiles[ly + lx * curW];
		return mapSystem.getBlock(x, y);
	}

	private BlockDefinition def(int x, int y) {
		BlockDefinition def = MapSystem.defs[(block(x, y) & Map.ID_MASK) >> Map.ID_BITS];
		// A block id without a definition is unknown terrain: not something to path through.
		return def == null ? MapSystem.defs[Blocks.STONE >> Map.ID_BITS] : def;
	}

	/** Rebuilds the connections of the node at a world tile. Returns the work it took, see {@link #FRAME_BUDGET}. */
	private int makePath(int x, int y) {
		PathGraph graph = pathSys.graph;
		PathNode node = graph.getNode(x, y);
		// The cell went away (or was taken over) since the bit was set: nothing to build.
		if (node == null) return 1;
		node.clearConnections();
		int cost = build(graph, node, x, y);
		node.trimConnections();
		return cost;
	}

	private int build(PathGraph graph, PathNode node, int x, int y) {
		//Gdx.app.log(TAG, "make path" + index);
		BlockDefinition under = def(x, y-1);
		if (under.isSolid){
			node.hasFloor = true;
		} else {
			node.hasFloor = false;
		}
		BlockDefinition current = def(x, y);
		if (current.isSolid) return 1;
		
		//run side
		BlockDefinition bl = def(x-1, y);
		BlockDefinition bbl = def(x-1, y-1);
		
		BlockDefinition br = def(x+1, y);
		BlockDefinition bbr = def(x+1, y-1);
		BlockDefinition bl2 = def(x-2, y);
		BlockDefinition bbl2 = def(x-2, y-1);
		BlockDefinition br2 = def(x+2, y);
		BlockDefinition bbr2 = def(x+2, y-1);
		BlockDefinition bl3 = def(x-3, y);
		BlockDefinition bbl3 = def(x-3, y-1);
		BlockDefinition br3 = def(x+3, y);
		BlockDefinition bbr3 = def(x+3, y-1);
		boolean runwayL = !bl2.isSolid && !bl3.isSolid && bbl2.isSolid && bbl3.isSolid;
		boolean runwayR = !br2.isSolid && !br3.isSolid && bbr2.isSolid && bbr3.isSolid;
		
		
		if (node.hasFloor){	
			
			if (!bl.isSolid && bbl.isSolid){
				PathNode to = graph.getNode(x-1, y);
				if (to != null){
					RunPathConnection c = Pools.obtain(RunPathConnection.class);
					c.from = node;
					c.to = to;		
					c.cost = RUN_COST;
					node.addConnection(c);
					if (c.to.y != c.from.y) throw new GdxRuntimeException("err " + c);
				}
			}
			
			
			if (!br.isSolid && bbr.isSolid){			
				PathNode to = graph.getNode(x+1, y);
				if (to != null){
					RunPathConnection c = Pools.obtain(RunPathConnection.class);
					c.from = node;
					c.to = to;		
					c.cost = RUN_COST;
					node.addConnection(c);
					if (c.to.y != c.from.y) throw new GdxRuntimeException("err " + c);
				}
			}
			
			///
			makeJumpConnections(
					(APathfindingJumpAndHold.NORMAL_JUMP | APathfindingJumpAndHold.DELAYED_REVERSE_JUMP 
							| APathfindingJumpAndHold.STANDING_DELAYED_RUN_JUMP | APathfindingJumpAndHold.STANDING_JUMP)
					, x, y, runwayL, node, graph, 1, false);
			makeJumpConnections(
					(APathfindingJumpAndHold.NORMAL_JUMP | APathfindingJumpAndHold.DELAYED_REVERSE_JUMP 
							| APathfindingJumpAndHold.STANDING_DELAYED_RUN_JUMP | APathfindingJumpAndHold.STANDING_JUMP)
					, x, y, runwayR, node, graph, -1, false);
			return FLOOR_COST;
			
		} else{//no floor
			//fall: only into a node that exists (not below the space, not into a chunk that is not loaded)
			if (!under.isSolid){	
				PathNode to = graph.getNode(x, y-1);
				if (to != null){
					FallPathConnection c = Pools.obtain(FallPathConnection.class);
					c.from = node;
					c.to = to;		
					c.cost = 1f/20f;
					node.addConnection(c);
					//Gdx.app.log(TAG, "fall" + index);
				}
			}
			
			//walljump
			if (bl.isSolid){
				makeJumpConnections(
						(APathfindingJumpAndHold.WALLJUMP | APathfindingJumpAndHold.WALLJUMP_FORWARD)
						, x, y, runwayL, node, graph, 1, true);
			}
			
			if (br.isSolid){
				makeJumpConnections(
						(APathfindingJumpAndHold.WALLJUMP | APathfindingJumpAndHold.WALLJUMP_FORWARD)
						, x, y, runwayL, node, graph, -1, true);
			}
			return AIR_COST;
		}
	}
	
	private void makeJumpConnections(int possibleKeys, int x, int y, boolean runway, PathNode node, PathGraph graph, int flipX, boolean isWallJump) {
		for (int i = 0; i < jumpBlocks.length; i++){
			int key = jumpKeys[i];
			if ((key & possibleKeys) == 0){
				//Gdx.app.log(TAG, "skip" + key + "  " + possibleKeys + " - " + (key & possibleKeys));
				continue;
			}
			Array<GridPoint2> blocks = jumpBlocks[i];
			FloatArray times = jumpTimes[i];
			boolean done = false;
			boolean st = isStand(key);
			boolean needsHeadroom = needsHeadroom(key);
			if (needsHeadroom){
				for (int c = 0; c < blocks.size; c++){
					GridPoint2 block = blocks.get(c);
					//Gdx.app.log(TAG, "try " + block);
					BlockDefinition def = def(x + block.x * flipX, y + block.y);
					BlockDefinition topDef = def(x + block.x * flipX, y + block.y + 1);

					if (def.isSolid || topDef.isSolid){
						if (st || runway)
							finishedJumpPath(node, graph, x, y, blocks, times, c-1, jumpKeys[i], i, st, flipX, isWallJump);
						done = true;
						break;
					}
				}

			} else {
				
				for (int c = 0; c < blocks.size; c++){
					GridPoint2 block = blocks.get(c);
					//Gdx.app.log(TAG, "try " + block);
					BlockDefinition def = def(x + block.x * flipX, y + block.y);
					if (def.isSolid){
						if (st || runway
								)
							finishedJumpPath(node, graph, x, y, blocks, times, c-1, jumpKeys[i], i, st, flipX, isWallJump);
						done = true;
						break;
					}
				}
			}
			if (!done){
				if (st || runway || isWallJump)
					finishedJumpPath(node, graph, x, y, blocks, times, blocks.size-1-1, jumpKeys[i], i, st, flipX, isWallJump);
				
			}
			
		}
	}

	private boolean needsHeadroom(int i) {
		i &= AStar.TYPE_MASK;
		return  (i & (APathfindingJumpAndHold.DELAYED_REVERSE_JUMP )) != 0;
	}

	private boolean isStand(int i) {
		i &= AStar.TYPE_MASK;
		return  (i & (APathfindingJumpAndHold.STANDING_DELAYED_RUN_JUMP | APathfindingJumpAndHold.STANDING_JUMP | APathfindingJumpAndHold.DELAYED_REVERSE_JUMP)) != 0;
		
	}

	private void finishedJumpPath(PathNode from, PathGraph graph, int x, int y, Array<GridPoint2> blocks, FloatArray times, int end, int jumpkey, int jumpIndex, boolean stand, int flipX, boolean isWallJump){
		
		if (end > 0);
		else return;

		int start = 1;
		if (isWallJump ) start = 2;

		for (int i = start; i <= end; i++){
			GridPoint2 block = blocks.get(i);
			float time = times.get(i);

			// Only into nodes that exist: an arc that leaves the loaded window (or the space) has no landing there.
			PathNode to = graph.getNode(x + block.x * flipX, y + block.y);
			if (to == null) continue;
			JumpPathConnection c = Pools.obtain(JumpPathConnection.class);
			c.from = from;
			c.to = to;
			c.key = jumpkey;
			c.index = jumpIndex;
			c.cost = time;
			c.stand = stand;
			c.isLeft = (flipX == -1);
			from.addConnection(c);
			c.isWallJump = isWallJump;
		}
	}

	public void registerJumpBlocks(Array<GridPoint2> blocks, FloatArray blockTimes, int index) {
		b.put(index, blocks);
		t.put(index, blockTimes);
	
		
		//Gdx.app.log(TAG,  "register " + index + "  " + blocks.size);
	}

	public void setJumpPaths() {
		//Gdx.app.log(TAG,  "JUMP PATHS JUMP PATHSJUOMPPATHSSPJAU)POAMPAHS)APSYSWTHSHPSAPO ");
		boolean again = jumpBlocks != null;
		Iterator<Entry<Array<GridPoint2>>> it = b.iterator();
		
		jumpBlocks = new Array[b.size];
		jumpTimes = new FloatArray[b.size];
		jumpKeys = new int[b.size];
		
 		int i = 0;
		while (it.hasNext()){
			Entry<Array<GridPoint2>> val = it.next();
			Array<GridPoint2> arr = val.value;
			int key = val.key;
			jumpBlocks[i] = arr;
			FloatArray time = t.get(key);
			jumpTimes[i] = time;
			jumpKeys[i] = key;
			//Gdx.app.log(TAG,  "hjgjh" + i);
			//Gdx.app.log(TAG,  "hjgjh" + arr.size);
			i++;

		}
		//if (true) throw new GdxRuntimeException("hkj ");

		// How far a block reaches into the graph: the widest and the highest/deepest arc of any table.
		int maxDx = 0, maxUp = 0, maxDown = 0;
		for (int k = 0; k < jumpBlocks.length; k++){
			Array<GridPoint2> arr = jumpBlocks[k];
			for (int c = 0; c < arr.size; c++){
				GridPoint2 block = arr.get(c);
				maxDx = Math.max(maxDx, Math.abs(block.x));
				maxUp = Math.max(maxUp, block.y);
				maxDown = Math.max(maxDown, -block.y);
			}
		}
		reach.set(maxDx, maxUp, maxDown);
		// Nodes built with other tables (or a smaller reach) are stale. A first call has nothing built yet.
		if (again){
			for (int m = 0; m < entities.size(); m++){
				Map map = mapM.get(entities.get(m));
				for (int bit = 0, n = map.width * map.height; bit < n; bit++) map.dirtyPath.set(bit);
			}
		}
	}
}
