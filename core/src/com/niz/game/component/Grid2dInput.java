package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.Vector2;

public class Grid2dInput implements Component, Poolable {
public GridPoint2 p = new GridPoint2();

	@Override
	public void reset() {
		p.set(0, 0);
	}
}
