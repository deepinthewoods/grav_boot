package com.niz;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Input.Keys;
import com.badlogic.gdx.InputAdapter;
import com.badlogic.gdx.math.Vector3;
import com.niz.component.Player;
import com.niz.component.Position;
import com.niz.system.CameraSystem;
import com.niz.system.MapRenderSystem;
import com.niz.system.ZoomSystem;
import com.niz.ui.ScreenController;

final class InputRouter extends InputAdapter {
	private final GameEngine engine;
	private final ScreenController screens;
	private final ImmutableArray<Entity> players;
	private final Vector3 point = new Vector3();

	InputRouter(GameEngine engine, ScreenController screens) {
		this.engine = engine;
		this.screens = screens;
		players = engine.getEntitiesFor(Family.all(Player.class, Position.class).get());
	}

	@Override
	public boolean keyDown(int key) {
		if (key == Keys.ESCAPE || key == Keys.BACK) return screens.back();
		if (!Main.isRelease && (key == Keys.C || key == Keys.X)) {
			engine.getSystem(MapRenderSystem.class).setProcessing(key == Keys.X);
			return true;
		}
		return false;
	}

	@Override
	public boolean touchDown(int x, int y, int pointer, int button) {
		if (players.size() > 0) {
			point.set(x, y, 0);
			engine.getSystem(CameraSystem.class).mapDrawCamera.unproject(point);
			engine.commands.requestPath(players.get(0).getId(), (int) point.x / Main.PPM, (int) point.y / Main.PPM);
		}
		return false;
	}

	@Override
	public boolean scrolled(int amount) {
		engine.getSystem(ZoomSystem.class).scaleBy(amount > 0 ? 1.2f : 1f/1.2f);
		return false;
	}
}
