package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class DragBlock implements Component, Poolable {

	public static final int MIN = 0, MAX = 1, MIN9 = 2, MAX9 = 3;;
	public int type;

	@Override
	public void reset() {
		type = 0;
	}
}
