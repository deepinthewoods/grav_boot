package com.niz.ui.widgets;

import com.badlogic.gdx.scenes.scene2d.ui.ButtonState;

import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.niz.game.item.Doing;
import com.niz.game.item.Item;

public class ItemEquipButton extends TextButton {
	public int index;
	public Item item;
	public Entity e;
	public ItemEquipButton(Skin skin) {
		super("Equip", skin);
	}
	
	public void setCheckedNoCallbacks(boolean checked){
		ButtonState.setChecked(this, checked);
	}

	public void set(int i, Item item, Entity e) {
		index = i;
		this.item = item;
		//setText(doing.name);
		
	}

}
