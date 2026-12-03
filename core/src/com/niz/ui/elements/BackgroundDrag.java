package com.niz.ui.elements;

import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.ActorGestureListener;
import com.niz.game.Input;

/**
 * Created by niz on 31/05/2014.
 */
public class BackgroundDrag extends UIElement {
    @Override
    protected void onInit(Skin skin) {
        //Table table = new Table();
        //table.setFillParent(true);
        //actor = table;
        //actor = new Button(skin);
    	final ActorGestureListener listener = new ActorGestureListener(){
            @Override
            public void pan(InputEvent event, float x, float y, float deltaX, float deltaY) {
                input.aim(x, y, deltaX);

               // Gdx.app.log(TAG, "drag"+x);

            }
            @Override
            public void touchDown(InputEvent event, float x, float y, int pointer, int button) {

                super.touchDown(event, x, y, pointer, button);
                if (event.isHandled()) return;
                input.aim(x, y, 0);
                input.button(Input.SCREEN_TOUCH, true);
                pressed = true;
            }
            
            
            

            @Override
			public void touchUp(InputEvent event, float x, float y,
					int pointer, int button) {
				
				super.touchUp(event, x, y, pointer, button);
				if (pressed) input.button(Input.SCREEN_TOUCH, false);
				pressed = false;
				input.cancelTouch();
			}

            @Override
            public void pinch(InputEvent event, Vector2 initialPointer1, Vector2 initialPointer2, Vector2 pointer1, Vector2 pointer2) {

                input.cancelTouch();
                if (pressed) input.button(Input.SCREEN_TOUCH, false);
                pressed = false;
                input.pinch(initialPointer1.x, initialPointer1.y, initialPointer2.x, initialPointer2.y, pointer1.dst(pointer2));
            }

           


        };
    	
    	actor = new Actor(){
			@Override
			public void act(float delta) {
				if (pressed) input.button(Input.SCREEN_TOUCH, true);
				super.act(delta);
			}
			
			
        	
        };
        actor.setSize(100000, 100000);//Gdx.graphics.getWidth(), Gdx.graphics.getHeight());//TODO listen for res changes



        actor.addListener(listener);
    }
    boolean pressed;
}
