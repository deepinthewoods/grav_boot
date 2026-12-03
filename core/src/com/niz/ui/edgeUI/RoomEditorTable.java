package com.niz.ui.edgeUI;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.ScrollPane;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.ui.TextButton;
import com.badlogic.gdx.scenes.scene2d.ui.Window;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener.ChangeEvent;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.niz.game.events.RoomDefinitionChanged;
import com.badlogic.ashley.signals.Listener;

public class RoomEditorTable extends Window {

	private TextButton saveButton;
	private Table table;
	private ScrollPane scroll;
	private Label borderLabel;
	private TextButton borderButtonL;
	private TextButton borderButtonR;
	private TextButton borderButtonU;
	private TextButton borderButtonD;
	public static final String TAG = "room editor table";
	private EngineNiz engine;
	private TextButton borderButtonMin;
	private TextButton borderButtonMax;
	private TextButton patchButtonMin;
	private TextButton patchButtonMax;
	
	public RoomEditorTable(EngineNiz engine, Skin skin){
		super("room details", skin);
		this.engine = engine;
		engine.events.roomDefinitionChanged.add(roomListener);
		onInit(skin);
	}
	
	
	protected void onInit(Skin skin) {
		// TODO Auto-generated method stub
		table = new Table();
		saveButton = new TextButton("save", skin, "mainmenu");
		saveButton.addListener(new ChangeListener(){
			@Override
			public void changed(ChangeEvent event, Actor actor) {
				Gdx.app.log(TAG, "save");
				engine.commands.saveRoom();
			}
			
		});
		//table.add(saveButton).height(48);
		
		borderLabel = new Label("border", skin);
		borderButtonMin = new TextButton("border min", skin, "mainmenu");
		borderButtonMax = new TextButton("border max", skin, "mainmenu");
		patchButtonMin = new TextButton("patch min", skin, "mainmenu"); 
		patchButtonMax = new TextButton("patch max", skin, "mainmenu"); 

		borderButtonMin.addListener(new ClickListener(){
			@Override
			public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
				//Gdx.app.log(TAG, "touch down");
				engine.commands.editRoomCorner(false, false);
				//Gdx.app.log(TAG, "clicked");
				return super.touchDown(event, x, y, pointer, button);
			}
		});
		borderButtonMax.addListener(new ClickListener(){
			@Override
			public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
				engine.commands.editRoomCorner(false, true);
				return super.touchDown(event, x, y, pointer, button);
			}
		});
		patchButtonMin.addListener(new ClickListener(){
			@Override
			public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
				engine.commands.editRoomCorner(true, false);
				return super.touchDown(event, x, y, pointer, button);
			}
		});
		patchButtonMax.addListener(new ClickListener(){
			@Override
			public boolean touchDown(InputEvent event, float x, float y, int pointer, int button) {
				engine.commands.editRoomCorner(true, true);
				return super.touchDown(event, x, y, pointer, button);
			}
		});
		
		scroll = new ScrollPane(table);
		scroll.setScrollingDisabled(true, false);
		scroll.setLayoutEnabled(true);
		//table.setFillParent(true);
		this.add(table).expand();//.fill();
		this.setSize(180, 300);
	}
	
	public void dispose() {
		engine.events.roomDefinitionChanged.remove(roomListener);
	}

	public void makeMenu(RoomDefinitionChanged room){
		table.clear();
		table.add(borderButtonMin).height(48);
		table.row();
		table.add(borderButtonMax).height(48);
		table.row();
		table.add(patchButtonMin).height(48);
		table.row();
		table.add(patchButtonMax).height(48);
		table.row();
		//table.add(nameButton);
		table.row();
		table.add(saveButton).height(48);
		table.row();
		//table.setSize(100,  5000);
		//this.setClip(true);
		//this.set
	}

	private final Listener<RoomDefinitionChanged> roomListener = (signal, room) -> makeMenu(room);
}
