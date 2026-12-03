package com.niz.ui.elements;

import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

/**
 * Created by niz on 31/05/2014.
 */
public class BackgroundTouchNone extends UIElement {
    private static final String TAG = "background toucher";
    @Override
    protected void onInit(Skin skin) {
        //Table table = new Table();
        //table.setFillParent(true);
        //actor = table;
        //actor = new Button(skin);
        actor = new Actor(){

			
        	
        };
        
        actor.setTouchable(Touchable.disabled);
        actor.setSize(100000, 100000);
        

    }
    
}
