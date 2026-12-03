package com.niz.ui.widgets;

import com.badlogic.gdx.scenes.scene2d.ui.ButtonState;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

public class ToggleableTextButton extends TextButton {
	public ToggleableTextButton(String text, Skin skin) {
		super(text, skin);
		// TODO Auto-generated constructor stub
	}

	public void setCheckedWithoutChanging(boolean b) {
		ButtonState.setChecked(this, b);
	}
}
