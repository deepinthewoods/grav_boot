package com.badlogic.gdx.graphics.g2d;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class BlockPart implements Component, Poolable {

	public int id;
	public int count;

	@Override
	public void reset() {
		id = count = 0;
	}
}
