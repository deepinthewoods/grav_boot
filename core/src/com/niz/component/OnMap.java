package com.niz.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.utils.Array;

public class OnMap implements Component, Poolable {

	public transient Map map;
	public transient Array<Map> maps = new Array<Map>();

	@Override
	public void reset() {
		map = null;
		maps.clear();
	}
}
