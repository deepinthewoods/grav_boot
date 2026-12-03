package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.Vector2;

public class CameraControl implements Component, Poolable {

	public Vector2 target = new Vector2(), offset = new Vector2();

	public void setOffset(int w, int h) {
		offset.add(w, h);
		
	}

	@Override
	public void reset() {
		target.setZero();
		offset.setZero();
	}
}
