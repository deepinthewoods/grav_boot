package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class LevelEntrance implements Component, Poolable {
public int index;

	@Override
	public void reset() {
		index = 0;
	}
}
