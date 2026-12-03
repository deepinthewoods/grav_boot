package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class Pathfind implements Component, Poolable{

	public int targetX, targetY;

	@Override
	public void reset() {
		targetX = targetY = 0;
	}
}
