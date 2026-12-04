package com.niz.game.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.utils.Pool.Poolable;

/**
 * Asks {@code PlaceAtStartSystem} to put the entity down in the active space once the chunk it needs is loaded: at the
 * explicit target {@code (x, y)} when {@link #hasTarget}, otherwise at the {@code LevelEntrance} with {@link #index}.
 */
public class PlaceAtStartPoint implements Component, Poolable {
public float delay;
public int index;
public boolean hasTarget;
public float x, y;

@Override
public void reset() {
		delay = 0f;
		index = 0;
		hasTarget = false;
		x = y = 0f;
	}

}
