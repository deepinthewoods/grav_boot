package com.niz.game.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.niz.game.Input;

/**
 * Created by niz on 29/05/2014.
 */
public class VectorInput4 implements Component, Poolable{
    public Vector2 v = new Vector2(), v2 = new Vector2(), v3 = new Vector2(), v4 = new Vector2();
    public int code;

    @Override
    public void reset() {
		code = 0;
		v.setZero();
		v2.setZero();
		v3.setZero();
		v4.setZero();
	}
}
