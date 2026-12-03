package com.niz.ui.elements;

import com.niz.game.GameEngine;
import com.niz.game.commands.ScreenInput;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.niz.ui.screens.UITable;

/**
 * Created by niz on 27/05/2014.
 *     //encompasses one element of the ui i.e. a controller, button, health display, etc.

 */
public abstract class UIElement {

    private static final String TAG = "UI element";
    protected ScreenInput input;
    public transient Actor actor;
    protected transient UITable parent;

    public UIElement(){

    }
    public void init(Skin skin, UITable parent, EngineNiz engine){
        this.parent = parent;
        input = ((GameEngine)engine).screenInput;
        onInit(skin);
    }

    /*
    for making the actor

     */
    protected abstract void onInit(Skin skin);

    public void addTo(Table table){
        table.add(actor);
    }

    public void onMaximize(){

    }

    public void onMinimize(){

    }

}
