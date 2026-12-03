package com.niz.ui.elements;


import java.util.Iterator;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Button.ButtonStyle;
import com.badlogic.gdx.scenes.scene2d.ui.ButtonGroup;
import com.badlogic.gdx.scenes.scene2d.ui.InventoryButton;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pool;
import com.niz.Main;
import com.niz.game.view.InventoryView;
import com.niz.game.view.InventoryView.Entry;
import com.niz.item.ItemDef;
import com.niz.ui.edgeUI.InventoryScreen;

public class ItemDisplay extends UIElement {

	private static final String TAG = "temdisplay";
	Table scrollPaneTable;
	private Pool<InventoryButton> pool;
	private Table backTable;
	private ScrollPane pane, infoPane;
	private Label info;
	private Table infoTable;
	private InventoryScreen editor;
	private EngineNiz engine;
	public Actor spacer;
	private boolean touchDisabled = false;


	//public InventoryInformationDisplay info;
	public ItemDisplay(InventoryScreen ed, EngineNiz engine) {
		//this.info = invDisplay;
		editor = ed;
		this.engine = engine;
	}

	@Override
	protected void onInit(Skin skin) {
		//if (true) throw new GdxRuntimeException("");
		Gdx.app.log(TAG, "INIT");
		final Skin sk = skin;
		
		pool = new Pool<InventoryButton>(){

			@Override
			protected InventoryButton newObject() {
				InventoryButton btn = new InventoryButton(sk);
				btn.addListener(new ClickListener(){

					@Override
					public boolean touchDown(InputEvent event, float x,
							float y, int pointer, int button) {
						//Gdx.app.log(TAG, "checked"+event.getClass());
						InventoryButton act = (InventoryButton) event.getListenerActor();
						ItemDef def = act.item.definition();
						info.setText(def.name + "\n\n"+ def.description);
						
						infoTable.clear();
						infoTable.add(info).left().width(Gdx.graphics.getWidth()/2);
						
						int slot = editor.belt.group.getCheckedIndex();
						engine.commands.equip(playerId, act.item.hash, slot);
						editor.belt.buttons[slot].setShaking();
						act.setShaking();
						return super.touchDown(event, x, y, pointer, button);
					}
					
				});
				return btn;
			}
			
		};
		
		scrollPaneTable = new Table();
		backTable = new Table();
		this.actor = backTable;
		pane  = new ScrollPane(scrollPaneTable);
		info = new Label("leb fgfdd afjklh lkjh lkjh lkj hlkj kj", skin, "inventory");
		info.setWrap(true);
		//info.setWidth(1);
		backTable.add(pane).left().top();
		
		infoTable = new Table();
		infoPane = new ScrollPane(infoTable);
		infoTable.add(info);
		infoTable.row();
		
		
		backTable.add(infoPane);
		
		backTable.row();
		/*Actor act = new Actor();
		act.setWidth(Gdx.graphics.getWidth()/2);
		backTable.add(act);*/
		spacer = new Actor();
		backTable.add(spacer);//*/
		
		//this.actor = new Actor();
		//table.setSize(Gdx.graphics.getWidth()/2f, Gdx.graphics.getHeight()*.82785f);
		//actor.debug();
		if (touchDisabled) backTable.setTouchable(Touchable.disabled);
	}
	ButtonGroup group = new ButtonGroup();
	
	
	private long playerId;
	private final Array<Entry> tmpItems = new Array<>();
	public void setFor(InventoryView view) {
		playerId = view.playerId;
		scrollPaneTable.clear();
		group.clear();
		for (int i = 0; i < buttons.size; i++){
			pool.free(buttons.get(i));
		}
		buttons.clear();
		
		tmpItems.clear();
		for (Entry item : view.items()) tmpItems.add(item);
		tmpItems.sort((a, b) -> a.definition().name.compareTo(b.definition().name));
		Iterator<Entry> iiter = tmpItems.iterator();
		int w = 0, maxW = Gdx.graphics.getWidth() / Main.prefs.inventory_button_width / 2 - 1;
		while (iiter.hasNext()){
			
			Entry item = iiter.next();
			InventoryButton butt = pool.obtain();
			butt.setFrom(item);
			group.add(butt);
			buttons.add(butt);
			scrollPaneTable.add(butt);
			if (w++ == maxW){
				w = 0;
				scrollPaneTable.row();
			}
		}
		scrollPaneTable.layout();
		//Gdx.app.log(TAG,  "updated "+buttons.size);
	}
	public Array<InventoryButton> buttons = new Array<InventoryButton>();
	
	public void resize(int w, int h, ButtonStyle bStyle){
		for (int i = 0; i < buttons.size; i++){
			buttons.get(i).setStyle(bStyle);
		}
		//backTable
		//.setWidth(w/2);
		
		backTable.invalidateHierarchy();
		spacer.setWidth(w);
		
		scrollPaneTable.invalidate();
		scrollPaneTable.layout();
	}

	public void disableTouch() {
		touchDisabled = true;
	}
}