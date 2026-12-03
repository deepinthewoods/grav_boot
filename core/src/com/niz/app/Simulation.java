package com.niz.app;

import com.niz.game.GameEngine;
import com.niz.util.Data;

import com.niz.game.item.ItemDefinitions;

import com.badlogic.gdx.files.FileHandle;
import com.niz.render.ViewState;
import com.niz.game.system.ProgressBarSystem;

/** Boots the same simulation systems as the desktop/Android game using only data files. */
public final class Simulation {
	public static GameEngine headless(FileHandle assets) {
		Data.init(assets.child("allpal.png"));
		ItemDefinitions.initItemDefs();
		GameEngine engine = new GameEngine();
		WorldSession session = new WorldSession(engine, null);
		SystemPhases.inputAndLoading(engine, new ProgressBarSystem());
		SystemPhases phases = new SystemPhases();
		ViewState view = new ViewState();
		phases.actions(assets, null);
		phases.physicsAndWorld(session);
		phases.zoomAndNavigation(view);
		phases.finish(engine, null, view);
		return engine;
	}

	private Simulation() {}
}
