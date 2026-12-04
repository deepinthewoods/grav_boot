package com.niz.game.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.graphics.g2d.TextureAtlas.AtlasSprite;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.badlogic.gdx.utils.Pools;
import com.niz.render.anim.Animations;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.KryoSerializable;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;

public class SpriteStatic implements Component, KryoSerializable, Poolable {
	public transient Sprite s;
	public boolean left;
	@Override
	public void write(Kryo kryo, Output output) {
		// A shared door sprite is saved as its index so that it comes back as the very same atlas sprite: drawing a door
		// needs its atlas region (offsets), which a plain sprite rebuilt from texture coordinates does not have.
		int doorIndex = -1;
		for (int i = 0; i < Animations.doors.length; i++) if (Animations.doors[i] == s) doorIndex = i;
		output.writeInt(doorIndex);
		output.writeFloat(s.getU());
		output.writeFloat(s.getV());
		output.writeFloat(s.getU2());
		output.writeFloat(s.getV2());
		output.writeFloat(s.getWidth());
		output.writeFloat(s.getHeight());
		output.writeBoolean(left);
	}
	
	@Override
	public void read(Kryo kryo, Input input) {
		int doorIndex = input.readInt();
		float u = input.readFloat(), v = input.readFloat(), u2 = input.readFloat(), v2 = input.readFloat();
		float width = input.readFloat(), height = input.readFloat();
		left = input.readBoolean();
		if (doorIndex >= 0 && doorIndex < Animations.doors.length && Animations.doors[doorIndex] != null) {
			s = Animations.doors[doorIndex];
			return;
		}
		s = Pools.obtain(Sprite.class);
		// Setting texture coordinates needs a texture to measure; a fresh pooled sprite (or a headless one) has none.
		if (s.getTexture() != null) {
			s.setU(u);
			s.setV(v);
			s.setU2(u2);
			s.setV2(v2);
		}
		s.setSize(width, height);
	}
	
	@Override
	public void reset() {
		// Atlas sprites are shared assets. Standalone sprites belong to the sprite pool.
		if (s != null && !(s instanceof AtlasSprite)) Pools.get(Sprite.class).free(s);
		s = null;
		left = false;
	}
	
}
