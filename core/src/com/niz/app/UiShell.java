package com.niz.app;

import com.niz.game.GameEngine;
import com.niz.ui.Styles;

import com.niz.ui.ScreenController;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatchN;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.utils.Scaling;
import com.badlogic.gdx.utils.viewport.ScalingViewport;
import com.badlogic.gdx.utils.viewport.ScreenViewport;
import com.badlogic.gdx.utils.viewport.Viewport;
import com.niz.ui.screens.CharacterScreen;
import com.niz.ui.screens.InventoryScreen;
import com.niz.ui.screens.MainMenu;
import com.niz.ui.screens.SettingsScreen;
import com.niz.ui.widgets.LoadingSpinner;

final class UiShell {
	final OrthographicCamera uiCamera = new OrthographicCamera(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
	private final OrthographicCamera camera = new OrthographicCamera();
	private final DebugHud hud = new DebugHud();
	Stage stage;
	ScreenController screens;
	MainMenu mainMenuScreen;
	InventoryScreen invScreen;
	private CharacterScreen charScreen;
	private SettingsScreen settingsScreen;
	private LoadingSpinner spinner;

	void createStage(Assets assets) {
		camera.setToOrtho(false, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
		stage = new Stage(new ScreenViewport(uiCamera), assets.batch);
	}

	void createScreens(GameEngine engine, WorldSession world, Assets assets) {
		Skin skin = assets.skin;
		charScreen = new CharacterScreen(engine, skin);
		charScreen.create(skin, stage, engine);
		charScreen.init(skin, stage, engine);

		settingsScreen = new SettingsScreen(skin, engine);
		settingsScreen.create(skin, stage, engine);
		settingsScreen.init(skin, stage, engine);
		settingsScreen.setObject(Main.prefs, "Settings");

		invScreen = new InventoryScreen(engine, skin, charScreen, settingsScreen, assets.shader);
		invScreen.create(skin, stage, engine);
		invScreen.init(skin, stage, engine);

		charScreen.invScreen = invScreen;
		settingsScreen.invScreen = invScreen;

		mainMenuScreen = new MainMenu(world, engine, skin);
		mainMenuScreen.create(skin, stage, engine);
		mainMenuScreen.init(skin, stage, engine);
		mainMenuScreen.addTo(stage);
		screens = new ScreenController(stage, mainMenuScreen, charScreen, settingsScreen, invScreen);
		spinner = new LoadingSpinner(engine, skin);
		stage.addActor(spinner);
	}

	void enterWorld(boolean editor) {
		stage.clear();
		invScreen.addTo(stage);
		invScreen.changeToHUD();
		invScreen.setRoomEditor(editor);
		if (spinner != null) stage.addActor(spinner);
	}

	void resize(int width, int height) {
		Main.ar = (float)width/(float)height;
		uiCamera.setToOrtho(false, width, height);
		uiCamera.position.set(width/2, height/2, 0);
		uiCamera.update();
		if (stage != null){
			Viewport viewport = new ScalingViewport(Scaling.none, width, height, uiCamera);
			stage.setViewport(viewport);
			stage.getViewport().update(width, height, true);
		}
	}

	void draw(float delta, GameEngine engine, Assets assets) {
		SpriteBatchN batch = assets.batch;
		if (stage != null){
			if (GameInstance.DEBUG_HUD) hud.draw(engine, batch, assets.font, camera);
			if (settingsScreen != null)settingsScreen.update();
			camera.update();
			assets.shapeR.setProjectionMatrix(uiCamera.combined);

			stage.act(delta);

			stage.getBatch().setShader(null);
			batch.enableBlending();
			stage.draw();
			if (invScreen != null){
				SpriteBatchN bat = (SpriteBatchN) stage.getBatch();
				invScreen.update(delta);
				invScreen.draw(assets.shapeR, bat, Styles.inventoryFont);
			}

		}
	}

	void dispose() {
		if (spinner != null) spinner.dispose();
		if (invScreen != null) invScreen.dispose();
		if (mainMenuScreen != null) mainMenuScreen.dispose();
		if (stage != null) stage.dispose();
	}
}
