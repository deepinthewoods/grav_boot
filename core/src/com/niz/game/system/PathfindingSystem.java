package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.ai.pfa.Connection;
import com.badlogic.gdx.ai.pfa.DefaultGraphPath;
import com.badlogic.gdx.ai.pfa.GraphPath;
import com.niz.game.pathfinding.AStar;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Pool;
import com.badlogic.gdx.utils.Pools;
import com.niz.game.pathfinding.PathConnection;
import com.niz.game.pathfinding.OutPath;
import com.niz.game.pathfinding.PathGraph;
import com.niz.game.pathfinding.PathHeuristic;
import com.niz.game.pathfinding.PathNode;
import com.niz.game.component.Body;
import com.niz.game.component.PathResult;
import com.niz.game.component.Pathfind;
import com.niz.game.component.Position;

public class PathfindingSystem extends EntitySystem {
	private Family family;
	private ImmutableArray<Entity> entities;
	private EngineNiz engine;
	ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);
	ComponentMapper<Pathfind> pathM = ComponentMapper.getFor(Pathfind.class);
	ComponentMapper<PathResult> resultM = ComponentMapper.getFor(PathResult.class);
	ComponentMapper<Body> bodyM = ComponentMapper.getFor(Body.class);

	private static final String TAG = "pathfinding system";
	private AStar<PathNode> finder;
	public PathGraph graph;
	public PathHeuristic heuristic;
	

	@Override
	public void addedToEngine(Engine engine) {
		family = Family.all(Position.class, Body.class, Pathfind.class).get();
		entities = engine.getEntitiesFor(family);
		this.engine = (EngineNiz) engine;
		
		graph = new PathGraph();
		
		finder = new AStar<PathNode>(graph, true);
		
		heuristic = new PathHeuristic();
	}
	
	/** What the search writes into: it holds the graph's own connections, which belong to the graph. */
	private final DefaultGraphPath<Connection<PathNode>> found = new DefaultGraphPath<Connection<PathNode>>();

	@Override
	public void update(float deltaTime) {
		for (int i = 0; i < entities.size(); i++){
			Entity e = entities.get(i);
			Pathfind path = pathM.get(e);
			Vector2 pos = posM.get(e).pos;
			Body body = bodyM.get(e);
			int x = (int) pos.x;
			int y = (int)(pos.y - body.height + .5f);
			// World coordinates. A node only exists where a map is loaded: an unloaded start or target has no path.
			PathNode startNode = graph.getNode(x, y);
			PathNode endNode = graph.getNode(path.targetX, path.targetY);
			
			e.remove(Pathfind.class);
			if (startNode != null && endNode != null){
				found.clear();
				int mask = 0xffffffff;
				boolean madePath = finder.searchConnectionPath(startNode, endNode, heuristic, found, mask);
				if (madePath){
					PathResult result = engine.createComponent(PathResult.class);
					result.path = snapshot(found);
					e.add(result);
				}
				else Gdx.app.log(TAG, "no path " + startNode + " -> " + endNode + " (expanded " + finder.lastExpanded + ")");
				found.clear();
			} else {
				Gdx.app.log(TAG, "no path: " + (startNode == null ? "start " + x + "," + y : "target " + path.targetX + "," + path.targetY) + " is not in a loaded map");
			}
			//Gdx.app.log(TAG, "path result " +  result.path.getCount() + "  " + startNode.connections.size);

			return;
		}
	}

	/**
	 * Copies a found path out of the graph. The graph rebuilds and recycles its connections and nodes while a follower is
	 * still walking the path (a block edit, a chunk streaming in or out), so a result must own its connections and
	 * the positions of their nodes.
	 */
	private OutPath snapshot(GraphPath<Connection<PathNode>> source) {
		OutPath out = connectionPathPool.obtain();
		out.clear();
		for (int i = 0; i < source.getCount(); i++){
			@SuppressWarnings("unchecked")
			PathConnection<PathNode> from = (PathConnection<PathNode>) source.get(i);
			@SuppressWarnings("unchecked")
			PathConnection<PathNode> copy = Pools.obtain(from.getClass());
			copy.copyFrom(from);
			copy.from = PathNode.snapshot(from.from);
			copy.to = PathNode.snapshot(from.to);
			out.add(copy);
		}
		return out;
	}
	
	
	private Pool<OutPath> connectionPathPool = new Pool<OutPath>(){

		@Override
		protected OutPath newObject() {
			return new OutPath();
		}
		
	};
	
	
	
}
