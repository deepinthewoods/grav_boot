package com.niz.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.niz.WorldDefinition;

public class SelectedPlayer implements Component, Poolable {
	// Retained for Kryo compatibility with existing component streams.
	public WorldDefinition def;

	@Override
	public void reset() {
		def = null;
	}
}
