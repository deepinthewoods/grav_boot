package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.Vector2;

public class LineBody implements Component, Poolable {
public Vector2 offsetA = new Vector2(), offsetB = new Vector2();

	@Override
	public void reset() {
		offsetA.setZero();
		offsetB.setZero();
	}
}
