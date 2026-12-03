package com.niz.ui.widgets;

import com.badlogic.gdx.scenes.scene2d.ui.ButtonState;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.reflect.Field;
import com.niz.ui.editor.EditorScreen;
import com.niz.ui.editor.EditorTable;
import com.niz.ui.editor.FieldButton;

public class EditorLabel extends TextButton implements FieldButton{

	public Object parentObject;
	private EditorScreen ed;
	public boolean isObject;
	
	public EditorLabel(String text, Skin skin, EditorScreen ed) {
		super(text, skin);
		this.ed = ed;
	}

	@Override
	public void apply() {
		ButtonState.setChecked(this, true);
		EditorTable parent = (EditorTable) getParent();
		parent.addToStack();
		ed.reTableStack();
		//Gdx.app.log("editor label", "CLICK");
	}

	
	
	
	
}
