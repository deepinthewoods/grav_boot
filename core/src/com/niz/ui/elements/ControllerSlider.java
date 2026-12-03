package com.niz.ui.elements;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Slider;

/**
 * Created by niz on 29/05/2014.
 */
public class ControllerSlider extends UIElement{
    @Override
    protected void onInit(Skin skin) {
        Slider s = new Slider(-1f, 1f, .01f, false, skin){
            @Override
            public void act(float dt){
                super.act(dt);
                if (!isDragging()){
                    setValue(getValue()/1.52f);
                }
            }

			
			
            
        };

        actor = s;
    }
}
