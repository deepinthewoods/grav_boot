package com.niz.game.pathfinding;

import com.badlogic.gdx.ai.pfa.Connection;
import com.badlogic.gdx.math.MathUtils;

public class PathConnection<N> implements Connection<N> {
	public N from, to;
	public float cost;
	public int key;
	/** Copies every field of {@code other}; the nodes are shared, so snapshot them first if the copy must outlive the graph. */
	public void copyFrom(PathConnection<N> other) {
		from = other.from;
		to = other.to;
		cost = other.cost;
		key = other.key;
	}

	@Override
	public float getCost() {
		return cost + MathUtils.random(.05f);
	}

	@Override
	public N getFromNode() {
		return from;
	}

	@Override
	public N getToNode() {
		// TODO Auto-generated method stub
		return to;
	}

	public String toString(){
		return ""+ getClass().getSimpleName() +"from: " + from + "\n" + 
				"to " + to + "\n" +  
				" cost " + cost;
	}
	
}
