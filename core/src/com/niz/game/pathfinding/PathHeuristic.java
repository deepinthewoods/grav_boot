package com.niz.game.pathfinding;

import com.badlogic.gdx.ai.pfa.Heuristic;

public class PathHeuristic implements Heuristic<PathNode> {

	@Override
	public float estimate(PathNode na, PathNode nb) {
		
		return (Math.max((float)(Math.abs(na.x - nb.x)) , Math.abs(na.y - nb.y))) / 20f;//manhattan distance
	}

}