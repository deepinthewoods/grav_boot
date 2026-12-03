package com.niz.ui.elements;

import com.niz.observer.SubjectKeys;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.BeltButton;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.DragListener;
import com.niz.game.view.InventoryView;
import com.niz.game.events.BeltToast;
import com.niz.observer.Subject;
import com.niz.observer.Subject.Event;
import com.niz.ui.edgeUI.InventoryScreen;

public class BeltTable extends UIElement {

	protected static final String TAG = "belt table";
	public BeltButton[] buttons;
	public ButtonGroup group = new ButtonGroup();
	private final EngineNiz engine;
	private final Subject screenNotifier;
	private long playerId;
	public BeltTable(EngineNiz engine) {
		this.engine = engine;
		screenNotifier = engine.getSubject(SubjectKeys.SCREEN);
	}

	public void refresh(InventoryView view) {
		playerId = view.playerId;
		for (int i = 0; i < buttons.length; i++) buttons[i].setFrom(view.slot(i));
		buttons[view.activeSlot].setChecked(true);
	}

	private TextButton doneButton;
	private Table t;
	private Table buttonTable;
	
	@Override
	protected void onInit(Skin skin) {
		buttons = new BeltButton[InventoryScreen.BELT_SLOTS];
		doneButton = new TextButton("OK", skin);
		doneButton.addListener(new ChangeListener(){

			@Override
			public void changed(ChangeEvent event, Actor actor) {
				screenNotifier.notify(null, Event.OK_BUTTON, null);
			}
			
		});
		t = new Table(skin);
		
		for (int i = 0; i < InventoryScreen.BELT_SLOTS; i++){
			buttons[i] = new BeltButton(skin);
			final int slot = i;
			buttons[i].addListener(new DragListener(){
				@Override
				public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
					buttons[slot].setChecked(true);
					engine.events.beltToast.dispatch(new BeltToast(playerId, slot));
					return super.touchDown(event, x, y, pointer, button);
				}

				@Override
				public void touchUp(InputEvent event, float x, float y, int pointer, int button) {
					super.touchUp(event, x, y, pointer, button);
					engine.commands.selectBeltSlot(playerId, slot);
				}
			});
			t.add(buttons[i]).padBottom(10);//.size(Main.prefs.inventory_button_width, Main.prefs.inventory_button_height);
			group.add(buttons[i]);
		}
		buttonTable = new Table();
		t.add(buttonTable);
		
		actor = t;

	}

	public void enableOk() {
		buttonTable.clear();
		

		buttonTable.add(doneButton).padBottom(10);
	}
	
	public void disableOk(){
		buttonTable.removeActor(doneButton);
	}

}
