package com.niz.game.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.niz.game.Input;

/**
 * Created by niz on 29/05/2014.
 */
public class ButtonInput implements Component, Poolable {
    public int code;


    @Override
    public void reset() {
		code = 0;
	}
}
