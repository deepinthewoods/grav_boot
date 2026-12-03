package com.niz.ui.widgets;

import com.badlogic.gdx.scenes.scene2d.ui.Button;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonState;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;

import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.InputListener;
import com.badlogic.gdx.graphics.g2d.Batch;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.niz.game.commands.ScreenInput;

public class MomentaryButton extends Button {

	private final int code;
	private final ScreenInput input;
	private boolean wasPressed;
	public int cutOff;
	public static final int CUTOFF_NONE = 0, CUTOFF_TOP_LEFT = 1, CUTOFF_TOP_RIGHT = 2;

	public MomentaryButton(Skin skin, int code, ScreenInput input) {
		super(skin, "momentaryButton");
		this.input = input;
		this.code = code;
		MomentaryButton.listenForEdges(this, code, input);
		//this.setFillParent(true);
	}

	static void listenForEdges(Button button, int code, ScreenInput input) {
		button.addListener(new InputListener() {
			private int activePointer = -1;

			@Override
			public boolean touchDown(InputEvent event, float x, float y, int pointer, int mouseButton) {
				if (activePointer != -1 || !button.isPressed()) return false;
				activePointer = pointer;
				input.button(code, true);
				return true;
			}

			@Override
			public void touchUp(InputEvent event, float x, float y, int pointer, int mouseButton) {
				if (activePointer == pointer) {
					activePointer = -1;
					input.button(code, false);
				}
			}
		});
	}

	public void setCheckedWithoutChanging(boolean b) {
		ButtonState.setChecked(this, b);
	}

	@Override
	public void act(float delta) {
		if (isPressed()){
			wasPressed = true;
			//Gdx.app.log("jkdsl", "act"+this.isPressed());
			input.button(code, true);
		} else if (wasPressed){
			wasPressed = false;
			input.button(code, false);

		}
		super.act(delta);
	}

	@Override
	public void draw(Batch batch, float parentAlpha) {
		//Gdx.app.log("momentarybutton", "draw"+getWidth());
		super.draw(batch, parentAlpha);
	}
	
	@Override
	public Actor hit (float x, float y, boolean touchable) {
		if (touchable && this.getTouchable() != Touchable.enabled) return null;
		if ( cutOff == CUTOFF_TOP_LEFT){
			y = getHeight() - y;
			float len = Math.min(getWidth(), getHeight())/2;
			if (x + y < len) return null;
		} else if ( cutOff == CUTOFF_TOP_RIGHT){
			y = getHeight() - y;
			x = getWidth() - x;
			float len = Math.min(getWidth(), getHeight())/2;
			if (x + y < len) return null;
		}
		
		return x >= 0 && x < getWidth() && y >= 0 && y < getHeight() ? this : null;
	}
	
}
