package com.niz.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.niz.Main;
import com.niz.entity.EntityFactory;

public class DragController implements Component, Poolable {

	public float scale = 1f;
	public float max = EntityFactory.CHAR_SELECT_CHARACTERS * EntityFactory.CHAR_SELECT_SPACING;
	public float min = 0;

	@Override
	public void reset() {
		scale = 1f;
		max = EntityFactory.CHAR_SELECT_CHARACTERS * EntityFactory.CHAR_SELECT_SPACING;
		min = 0;
	}
}
