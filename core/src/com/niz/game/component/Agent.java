package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class Agent implements Component, Poolable {

	public boolean isFinished;

	@Override
	public void reset() {
		isFinished = false;
	}
}
