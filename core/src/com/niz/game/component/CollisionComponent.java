package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class CollisionComponent implements Component, Poolable {

	public static final int RIGHT = 0, LEFT = 1, TOP = 2, BOTTOM = 3;
	public boolean disabled, onSlope;
	public int side;
	public int block;

	@Override
	public void reset() {
		disabled = onSlope = false;
		side = block = 0;
	}
}
