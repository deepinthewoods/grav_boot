package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class Player implements Component, Poolable {
	public int index = 0;

	@Override
	public void reset() {
		index = 0;
	}
}
