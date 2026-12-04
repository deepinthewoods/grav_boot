package com.niz.app;

import com.niz.world.map.OverworldSystem;

import com.niz.game.GameEngine;
import com.niz.util.Data;
import com.niz.util.SimplexNoise;
import com.niz.world.WorldDefinition;
import com.niz.world.persistence.EntitySerializationSystem;

import com.niz.game.commands.WorldMenu;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.utils.Array;
import com.niz.game.component.PathfinderPreLog;
import com.niz.game.component.DragOption;
import com.niz.game.component.SelectedPlayer;
import com.niz.game.system.*;

public final class WorldSession implements WorldMenu {
	private final GameEngine engine;
	private final UiShell ui;
	private WorldDefinition definition;

	public WorldSession(GameEngine engine, UiShell ui) {
		this.engine = engine;
		this.ui = ui;
	}

	public WorldDefinition definition() { return definition; }

	/** For tests and headless setups, which have no main menu to run {@link #startWorld}. */
	void setDefinition(WorldDefinition definition) { this.definition = definition; }

	/**
	 * Saves the world synchronously (pausing, disposing): settles the worker jobs, writes every loaded chunk of the
	 * active space in place (nothing is detached, so the game can simply carry on after a pause), then {@code player.e}
	 * with the players and their location.
	 */
	public void save() {
		if (definition == null || definition.folder == null) return;
		WorkerSystem workers = engine.getSystem(WorkerSystem.class);
		OverworldSystem overworld = engine.getSystem(OverworldSystem.class);
		if (workers != null && overworld != null) {
			workers.drainAll();
			overworld.saveLoadedChunks();
		}
		engine.getSystem(EntitySerializationSystem.class).saveAllNow(definition.folder);
	}

	private void enterWorld(WorldDefinition def, boolean restore) {
		if (ui != null) ui.enterWorld(def.isRoomEditor);
		OverworldSystem overworld = engine.getSystem(OverworldSystem.class);
		overworld.simplexNoise = new SimplexNoise(def.seed);
		overworld.setProcessing(true);
		definition = def;
		ParallaxBackgroundSystem parall = engine.getSystem(ParallaxBackgroundSystem.class);
		if (parall != null) parall.setProcessing(true);
		Array<PooledEntity> playerArr = Data.entityArrayPool.obtain();
		if (restore) {
			engine.getSystem(EntitySerializationSystem.class).loadGame(def.folder, playerArr);
			ImmutableArray<Entity> choices = engine.getEntitiesFor(Family.all(DragOption.class).get());
			for (int i = choices.size() - 1; i >= 0; i--) engine.removeEntity(choices.get(i));
			overworld.stopNewGameScreen();
		}

		overworld.startLoadingChunksFor(playerArr);
		engine.getSystem(PathfindingUpdateSystem.class).setJumpPaths();
	}


	private static final Family PATH_LOGGERS = Family.one(PathfinderPreLog.class).get();

	@Override
	public long tick() { return engine.tick; }

	@Override
	public boolean readyToStart() {
		return engine.getEntitiesFor(PATH_LOGGERS).size() == 0;
	}

	@Override
	public void startWorld(WorldDefinition def) {
		if (def.folder.child("player.e").exists()) {
			enterWorld(def, true);
			return;
		}
		DragControllerSystem drag = engine.getSystem(DragControllerSystem.class);
		Entity player = drag.getSelectedPlayerEntity();
		if (player == null) return;
		player.add(engine.createComponent(SelectedPlayer.class));
		enterWorld(def, false);
	}
}
