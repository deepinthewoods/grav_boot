package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.Vector2;

public class WeaponSensor implements Component, Poolable {
public long parent;
public Vector2 prevOffsetA = new Vector2(), prevOffsetB = new Vector2();
public int guideLayer;
public int limbIndex;
public int itemID;

	@Override
	public void reset() {
		parent = 0;
		guideLayer = limbIndex = itemID = 0;
		prevOffsetA.setZero();
		prevOffsetB.setZero();
	}
}
