package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class BitmaskedCollisions implements Component, Poolable {
public int startBit;

	@Override
	public void reset() {
		startBit = 0;
	}
}
