package com.niz.app;

import com.niz.world.map.MapSystem;
import com.niz.world.map.OverworldSystem;

import com.niz.game.GameEngine;
import com.niz.world.persistence.EntitySerializationSystem;

import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.gdx.files.FileHandle;
import com.niz.game.system.AutoGibSystem;
import com.badlogic.gdx.utils.Array;
import com.niz.game.commands.CommandSystem;
import com.niz.game.physics.BitmaskedCollisionFilter;
import com.niz.render.ViewState;
import com.niz.game.system.*;

/** Fixed and frame clocks each traverse this same legacy registration order.
 * Some world and input systems historically run among the rendering passes. */
final class SystemPhases {
	static void inputAndLoading(GameEngine engine, ProgressBarSystem progress) {
		Array<EntitySystem> loading = new Array<>();
		loading.add(new CommandSystem(engine.commandQueue));
		loading.add(new WorkerSystem());
		progress.priority = 100000; // HUD runs last. Its attach callback supplies WorkerSystem.progressSys.
		loading.add(progress);
		engine.addSystems(loading);
	}

	private final Array<EntitySystem> systems = new Array<>();

	void actions(FileHandle files, Assets assets) {
		if (assets != null) systems.add(new ShaderSystem(assets.shader));

		// Input, selection and actions. Actions see collision results from the previous tick.
		systems.add(new RoomSystem());
		systems.add(new RoomCatalogSystem(files));
		systems.add(new DragControllerSystem());
		systems.add(new PlaceAtStartSystem());
		systems.add(new SpawnSystem());
		systems.add(new OnMapSystem());
		systems.add(new MapCollisionSystem(new BitmaskedCollisionFilter()));
		systems.add(new ActionSystem());
		systems.add(new SpriteAnimationUpdateSystem());
	}

	void physicsAndWorld(WorldSession session) {
		systems.add(new Physics2dSystem());
		systems.add(new LineMapCollisionSystem());
		systems.add(new BucketSystem());
		systems.add(new PickUpCollisionsSystem());
		systems.add(new HealthSystem());
		systems.add(new MapSystem());
		OverworldSystem world = new OverworldSystem(session);
		world.setProcessing(false);
		systems.add(world);
		systems.add(new DoorSystem());
		systems.add(new SpeedLimitSystem());
		systems.add(new EntitySerializationSystem());
		systems.add(new RandomMapUpdateSystem());
	}

	void zoomAndNavigation(ViewState view) {
		systems.add(new ZoomSystem(view));
		systems.add(new PathfindingSystem());
		// Resolves PathfindingSystem and MapSystem when the whole group is attached.
		systems.add(new PathfindingUpdateSystem());
	}

	void finish(GameEngine engine, Assets assets, ViewState view) {
		// Camera and ordered render passes. Race and weapon updates retain their slots.
		LightUpdateSystem lights = null;
		if (assets != null) {
			LightRenderSystem lightRender = new LightRenderSystem(assets.batch);
			lights = new LightUpdateSystem(assets.batch, lightRender);
			systems.add(new PreRenderSystem());
			systems.add(new CameraSystem(view));
			systems.add(new ParallaxBackgroundRenderNoBufferSystem());
			systems.add(new BufferStartSystem());
			systems.add(lights);
			systems.add(lightRender);
			systems.add(new ShapeRenderingSystem());
			systems.add(new ParallaxBackgroundSystem());
			systems.add(new MapRenderSystem(assets.mapBatch, assets.tileTexture, lights));
		}
		systems.add(new RaceSystem());
		if (assets != null) systems.add(new RaceRenderSystem());
		systems.add(new WeaponSensorSystem());
		if (assets != null) {
			systems.add(new SpriteAnimationSystem(assets.rightBatch, lights));
			systems.add(new BufferEndSystem(assets.batch, assets.blankNormalTexture));
			systems.add(new LineBatchSystem(lights));
			systems.add(new LineBatchPostSystem());
			systems.add(new AutoGibSystem());
			systems.add(new DragBlockSystem());
		}
		systems.add(new InventorySystem());
		systems.add(new AgentSystem());
		systems.add(new SelectedPlayerSystem());
		systems.add(new PlayerInputSystem());
		engine.addSystems(systems);
		systems.clear();
	}
}
