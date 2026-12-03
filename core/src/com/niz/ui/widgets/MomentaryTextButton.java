package com.niz.ui.widgets;

import com.badlogic.gdx.scenes.scene2d.ui.ButtonState;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import com.niz.game.commands.ScreenInput;

public class MomentaryTextButton extends TextButton {

	private final int code;
	private final ScreenInput input;
	private boolean wasPressed;

	public MomentaryTextButton(String string, Skin skin, int code, ScreenInput input) {
		super(string, skin);
		this.input = input;
		this.code = code;
		MomentaryButton.listenForEdges(this, code, input);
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
	
	
}
