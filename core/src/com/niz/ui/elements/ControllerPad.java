package com.niz.ui.elements;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Touchpad;

/**
 * Created by niz on 30/05/2014.
 */
public class ControllerPad extends UIElement {
    @Override
    protected void onInit(Skin skin) {
        Touchpad p = new Touchpad(.1f, skin);
        //p.setScale(12f);
        p.getStyle().background.setMinHeight(100f);
        p.getStyle().background.setMinWidth(100f);
        actor = p;
    }
}
