package com.niz.ui.elements;

import com.badlogic.gdx.scenes.scene2d.ui.MomentaryButton;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;

/**
 * Created by niz on 29/05/2014.
 */
public class ControllerButton extends UIElement{
    public String text;
    private final int code;
	public MomentaryButton but;

    public ControllerButton(String text, int code){
        this.text = text;
        this.code = code;

    }

    @Override
    protected void onInit(Skin skin) {
        but = new MomentaryButton(skin, code, input){

			
        	
        };
        //if (text != null) b.add(new Label(text, skin));
        Table tab = new Table();
        //tab.add(new Actor()).fillX();
       // tab.add(but);
       // but.setFillParent(true);
        
        actor = but;

    }
    
    
    
}
