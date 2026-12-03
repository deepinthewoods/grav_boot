package com.niz.ui.widgets;

import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.niz.ui.elements.UIElement;

public class StartGameButton extends UIElement {

	@Override
	protected void onInit(Skin skin) {
		actor = new TextButton("Start", skin, "mainmenu");
	}
}
