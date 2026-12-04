package com.niz.app;

import com.niz.game.GameEngine;
import com.niz.world.WorldDefinition;
import com.niz.util.Data;

import com.niz.game.item.ItemDefinitions;

import com.badlogic.gdx.files.FileHandle;
import com.niz.render.ViewState;
import com.niz.game.system.ProgressBarSystem;
import com.niz.game.system.WorkerSystem;

/** Boots the same simulation systems as the desktop/Android game using only data files. */
public final class Simulation {
	public static GameEngine headless(FileHandle assets) {
		return headless(assets, null);
	}

	/** As {@link #headless(FileHandle)}, in a world described by {@code definition} (its folder is where chunks are saved). */
	public static GameEngine headless(FileHandle assets, WorldDefinition definition) {
		return headless(assets, definition, false);
	}

	/**
	 * As above, choosing whether world jobs compute on a background thread ({@code threaded}) or inline, one per update
	 * (the default: deterministic). A threaded engine owns a daemon thread that {@code engine.dispose()} stops.
	 */
	public static GameEngine headless(FileHandle assets, WorldDefinition definition, boolean threaded) {
		Data.init(assets.child("allpal.png"));
		ItemDefinitions.initItemDefs();
		GameEngine engine = new GameEngine();
		WorldSession session = new WorldSession(engine, null);
		if (definition != null) session.setDefinition(definition);
		SystemPhases.inputAndLoading(engine, new ProgressBarSystem());
		engine.getSystem(WorkerSystem.class).setThreaded(threaded);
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
