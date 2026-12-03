package com.niz.ui.screens;

import com.niz.ui.widgets.StartGameButton;

import com.niz.game.GameEngine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.niz.game.view.CharacterView;
import com.niz.ui.elements.BackgroundTouchNone;
import com.niz.ui.elements.RaceSelector;
import com.niz.ui.elements.SkillSelector;
import com.niz.ui.elements.UIElement;

public class CharacterScreen extends EdgeUI {
	private static final String TAG = "character screen"
			;
	public boolean on;
	public InventoryScreen invScreen;
	private Stage theStage;
	private GameEngine engine;
	RaceSelector raceSelector;
	public StartGameButton startGameButton;

	public CharacterScreen(GameEngine engine, Skin skin){
		this.engine = engine;
		 sides[0] = new UITable();
		 sides[0].min = new UIElement[1];
		 //sides[0].min[0] = new ControllerPad();
		 //table.row();
		 startGameButton = new StartGameButton();
		
		 sides[1] = new UITable();
		 sides[1].min = new UIElement[1];
		 //sides[1].max = new UIElement[1];
		 //table.row();
		 
		 sides[2] = new UITable();
		 sides[2].min = new UIElement[1];
		 //sides[2].min[0] = new ControllerPad();
		 //table.row();
		 
		 sides[3] = new UITable();
		 sides[3].vertical = true;
		 sides[3].min = new UIElement[1];
		 // sides[3].min[0] = new BlockSelector();
		 // sides[3].max = new UIElement[1];
		 //sides[3].max[0] = new BlockColorSelector();
		 table.row();
		 
		 sides[4] = new UITable();
		 sides[4].min = new UIElement[1];
		 //sides[4].min[0] = new ControllerPad();
		 // table.row();
		 
		 sides[5] = new UITable();
		 sides[5].min = new UIElement[1];
		 
		 //expandX[1] = true;
		 raceSelector = new RaceSelector();
		 sides[0].min[0] = raceSelector;
		 sides[1].min[0] = new SkillSelector();
		 sides[5].min[0] = startGameButton;
		 //sides[5].min[0] = new ControllerPad();
		 //table.row();
		 
		 sides[6] = new UITable();
		 sides[6].min = new UIElement[1];
		 //ControllerSliderBoolean slider = new ControllerSliderBoolean();;
		 //sides[6].min[0] = slider;
		 //sides[6].table.getCells().get(0).expand();
		 //table.row();
		 //this.expandX[6] = true;
		 
		 
		 sides[7] = new UITable();
		 sides[7].min = new UIElement[1];
		 //sides[7].min[0] = new ControllerButton("T", 0);
		 //table.row();
		 
		 sides[8] = new UITable();
		 sides[8].min = new UIElement[1];
		 //sides[8].min[0] = new ControllerButton("T", 0);
		 //ButtonPad btnPad = new ButtonPad();
		 //sides[8].min[0] = btnPad; 
		 
		 //table.row();
		 
		 /*for (int y = 0, i = 0; y < 3; y++){
	            for (int x = 0; x < 3; x++, i++){
	                sides[i] = new UITable();
	                sides[i].min = new UIElement[1];
	                sides[i].min[0] = new ControllerSlider();
	            }
	            table.row();
	        }*/
		 back = new BackgroundTouchNone();
		
	}
	public void close(){
		long id = CharacterView.playerId(engine);
		if (id < 0) return;
		engine.commands.populatePaperdoll(id, raceSelector.selection());
		
		theStage.clear();
		invScreen.addTo(theStage);
		on = false;
	}
	
	

	@Override
	public void addTo(Stage stage) {
		Gdx.app.log(TAG, "add to stage");
		on = true;
		super.addTo(stage);
	}

	@Override
	public void init(Skin skin, Stage stage, EngineNiz engine) {
		
		super.init(skin, stage, engine);
		theStage = stage;
	}

}
