package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.GridPoint2;

public class RoomDefinition implements Component, Poolable {
public static final String FILE_NAME = "room.json";
public GridPoint2 min9 = new GridPoint2(), max9 = new GridPoint2(), 
min = new GridPoint2(), max = new GridPoint2();

	@Override
	public void reset() {
		min.set(0, 0);
		max.set(0, 0);
		min9.set(0, 0);
		max9.set(0, 0);
	}
}
