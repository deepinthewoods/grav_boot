package com.niz.app;

import com.niz.world.map.OverworldSystem;

import com.niz.game.GameEngine;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.InputMultiplexer;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.niz.game.action.core.ProgressAction;
import com.niz.game.entity.EntityFactory;
import com.niz.game.system.*;

/** Frame numbers preserve the original loader cadence while the fixed clock is running. */
final class Bootstrap extends ProgressAction {
	private record Phase(int frame, Runnable load) {}
	private final Phase[] phases;
	private final ProgressBarSystem progress;
	private int frame, next;

	Bootstrap(GameInstance game, Assets assets, UiShell ui, WorldSession session, ProgressBarSystem progress) {
		this.progress = progress;
		GameEngine engine = game.engine;
		SystemPhases systems = new SystemPhases();
		phases = new Phase[] {
			new Phase(1, () -> assets.uiAtlas = new TextureAtlas(Gdx.files.internal("ui.atlas"))),
			new Phase(2, () -> assets.playerAtlas = new TextureAtlas(Gdx.files.internal("player.atlas"))),
			new Phase(3, () -> assets.atlas = new TextureAtlas(Gdx.files.internal("tiles.atlas"))),
			new Phase(4, () -> {
				assets.loadGraphics(engine);
				ui.createStage(assets);
				systems.actions(Gdx.files.internal(""), assets);
			}),
			new Phase(5, () -> systems.physicsAndWorld(session)),
			new Phase(11, () -> systems.zoomAndNavigation(game.viewState)),
			new Phase(19, () -> {
				systems.finish(engine, assets, game.viewState);
				game.resize();
			}),
			new Phase(24, () -> ui.createScreens(engine, session, assets)),
			new Phase(25, () -> {
				Gdx.input.setInputProcessor(new InputMultiplexer(new InputRouter(engine, ui.screens), ui.stage));
				EntityFactory.spawnDragger(engine);
				EntityFactory.spawnCamera(engine);
				engine.getSystem(OverworldSystem.class).setForNewGameScreen();
				engine.getSystem(WorkerSystem.class).addWorker(new ProgressAction() {
					public void update(float dt) {
						new EntityFactory(engine).makeLevelSelection(engine);
						isFinished = true;
					}
				});
				game.resize();
			})
		};
	}

	@Override
	public void update(float dt) {
		if (next < phases.length && frame == phases[next].frame()) phases[next++].load().run();
		isFinished = frame == 30;
		progress.setProgressBar(progressBarIndex, ++frame / 30f);
	}
}
