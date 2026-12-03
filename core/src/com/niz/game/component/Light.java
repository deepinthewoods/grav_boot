package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.ResettableHeapNode;
import com.niz.app.Main;

public class Light extends ResettableHeapNode implements Component, Poolable {
	public static final int CHARACTER_SPRITES_LAYER_LEFT = 0, CHARACTER_SPRITES_LAYER_RIGHT = 1, MAP_BACK_LAYER = 2
			, MAP_FRONT_LAYER = 3, MAP_LIT_LAYER = 4, MAP_FOREGROUND_LAYER = 5, ITEM_LAYER = 6;
	public static final int MAX_LAYERS = 7;
	public int falloffIndex, height;

    /**
	 * 
	 */
	//public Vector3 falloff = new Vector3(.053f, .13f, 35f);
	
	public Light() {
		super(1);
		// TODO Auto-generated constructor stub
	}

	/**
	 * world position of light
	 */
	public Vector3 position = new Vector3(.5f,.5f, 0);

	/**
	 * maximum number of squares this light cann affect
	 */
	public int range = 8;
	//public Vector3[] ambientColor ={ new Vector3(1f, 1f, 1f), new Vector3(.007f, .007f, .007f), new Vector3(.01f, .01f, .01f)};
	/**
	 * light intensities for point light and ambient
	 */

	public boolean isOn = true;

	public Vector3[] falloff = {
			new Vector3(.14f, .3f, 5f)//character l
			, new Vector3(.14f, .3f, 5f)//character r
			, new Vector3(.94f, 9f, 10f)//map back layer
			, new Vector3(.14f, .3f, 5f)//map front
			, new Vector3(.14f, .3f, 5f)//map lit
			, new Vector3(.14f, .3f, 5f)//map fg
			, new Vector3(.14f, .3f, 5f)//item layer ie inv
			}
	;

	// Every layer uses a 2px light height. The back layer used to declare 16px, but before the
	// per-layer uniform fix the shader only ever saw layer 0's value; 16px with the back layer's
	// steep falloff leaves it completely black.
	public float[] yOffset = {Main.PX*2, Main.PX*2, Main.PX*2, Main.PX*2, Main.PX*2, Main.PX*2, Main.PX*2};

	public float[] ambientIntensity = {.03f, .03f, .03f, .3f, .03f, .03f, .03f};

	@Override
	public void reset() {
		resetHeapNode(1);
		falloffIndex = height = 0;
		position.set(.5f, .5f, 0);
		range = 8;
		isOn = true;
		for (int i = 0; i < MAX_LAYERS; i++) {
			falloff[i].set(.14f, .3f, 5f);
			yOffset[i] = Main.PX * 2;
			ambientIntensity[i] = .03f;
		}
		falloff[MAP_BACK_LAYER].set(.94f, 9f, 10f);
		ambientIntensity[MAP_FRONT_LAYER] = .3f;
	}
}
