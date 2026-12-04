package com.niz.app;

import com.niz.game.GameEngine;
import com.niz.world.WorldDefinition;

import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Screen;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.SpriteBatchN;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.niz.game.commands.WorldMenu;
import com.niz.render.Resizable;
import com.niz.render.ViewState;
import com.niz.game.system.ProgressBarSystem;
import com.niz.game.system.WorkerSystem;

public class GameInstance implements Screen, WorldMenu {
	public static boolean DEBUG_HUD = !Main.isRelease;
	public final ViewState viewState = new ViewState();
	public GameEngine engine;
	private GameLoop loop;
	private Assets assets;
	private UiShell ui;
	private WorldSession world;
	private ProgressBarSystem progress;
	private boolean showingLogo = true;
	private boolean accelerated;

	public void create(boolean accelerated, boolean newGame) {
		this.accelerated = accelerated;
		engine = new GameEngine();
		assets = new Assets();
		ui = new UiShell();
		world = new WorldSession(engine, ui);
		loop = new GameLoop(engine);
		progress = new ProgressBarSystem(ui.uiCamera, assets.batch);
		SystemPhases.inputAndLoading(engine, progress);
		engine.getSystem(WorkerSystem.class).setThreaded(Main.threadedWorldJobs);
		engine.getSystem(WorkerSystem.class).setJobDelayMs(Main.worldJobDelayMs);
		engine.getSystem(WorkerSystem.class).addWorker(new Bootstrap(this, assets, ui, world, progress));
		resize();
	}

	public Stage getStage() { return ui.stage; }
	public boolean showingLogo() { return showingLogo; }
	public boolean mainMenuShowing() {
		return ui.mainMenuScreen != null && ui.stage.getActors().contains(ui.mainMenuScreen.getTable(), false);
	}

	void resize() { resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight()); }

	@Override
	public void resize(int width, int height) {
		viewState.width = width;
		viewState.height = height;
		ui.resize(width, height);
		for (EntitySystem system : engine.getSystems()) {
			if (system instanceof Resizable) ((Resizable) system).resize(width, height);
		}
		if (ui.invScreen != null) ui.invScreen.resize();
	}

	@Override
	public void render(float delta) {
		if (accelerated) delta *= 8f;
		Gdx.gl.glClearColor(0, 0, 0, 1);
		Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
		SpriteBatchN batch = assets.batch;
		batch.setColor(Color.WHITE);
		loop.frame(delta);
		if (engine.getSystem(WorkerSystem.class).allPaused) showingLogo = false;
		if (showingLogo) {
			float h = Gdx.graphics.getWidth()/20, w = h*3;
			float x = Gdx.graphics.getWidth()/2 - w/2, y = Gdx.graphics.getHeight()/2 - h/2;
			batch.getProjectionMatrix().setToOrtho2D(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
			batch.begin();
			batch.draw(assets.logo, x, y, w, h);
			batch.end();
		} else {
			ui.draw(delta, engine, assets);
		}
		progress.drawNew(batch);
	}

	@Override public long tick() { return world.tick(); }
	@Override public boolean readyToStart() { return world.readyToStart(); }
	@Override public void startWorld(WorldDefinition def) { world.startWorld(def); }
	@Override public void pause() { world.save(); }
	@Override public void resume() {}
	@Override public void show() {}
	@Override public void hide() {}

	@Override
	public void dispose() {
		world.save();
		ui.dispose();
		engine.dispose();
		assets.dispose();
	}
}
