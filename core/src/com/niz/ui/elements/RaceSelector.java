package com.niz.ui.elements;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.niz.game.view.CharacterView;

public class RaceSelector extends UIElement {

	private static final String TAG = "race selector";
	RaceSelectionButton[] buttons = new RaceSelectionButton[CharacterView.PARTS];

	
	@Override
	protected void onInit(Skin skin) {
		Table table = new Table();
		
		for (int i = 0; i < CharacterView.PARTS; i++){
			buttons[i] =new RaceSelectionButton(i, skin);
			table.add(buttons[i]).width(Gdx.graphics.getWidth()/2).left();
			table.row();
		}
		
		actor = table;
	}

	public int[] selection() {
		int[] races = new int[buttons.length];
		for (int i = 0; i < races.length; i++) races[i] = buttons[i].current;
		return races;
	}
}
