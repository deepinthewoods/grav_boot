package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class DragOption implements Component, Poolable {

	public float spacing;
	public boolean disabled;
	public boolean multiDraw;
	public boolean selected;

	@Override
	public void reset() {
		spacing = 0;
		disabled = multiDraw = selected = false;
	}
}
