package com.niz.app;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatchN;
import com.badlogic.gdx.math.Vector2;
import com.niz.game.action.core.ActionList;
import com.niz.game.component.Physics;
import com.niz.game.component.Player;
import com.niz.game.component.Position;

final class DebugHud {
	private static final Family HUD_PLAYERS = Family.one(Player.class).get();
	private static final int HUD_REFRESH_FRAMES = 10;
	private int hudFramesUntilRefresh;
	private String hudText;

	void draw(EngineNiz engine, SpriteBatchN batch, BitmapFont font, OrthographicCamera camera) {
		ImmutableArray<Entity> players = engine.getEntitiesFor(HUD_PLAYERS);
		if (players.size() == 0) return;
		if (hudFramesUntilRefresh == 0){
			Entity player = players.get(0);
			Physics physics = player.getComponent(Physics.class);
			if (physics == null) return;
			Vector2 pos = player.getComponent(Position.class).pos;
			hudText = "\n" + (physics.onGround ? "ground" : "")
					+ "\n" + (physics.wasOnGround2 ? "wasGround" : "")
					+ "\n" + (physics.onSlope ? "slope" : "")
					+ "\n" + player.getComponent(ActionList.class)
					+ "\n" + String.format("%.1f,%.1f", pos.x, pos.y);
			hudFramesUntilRefresh = HUD_REFRESH_FRAMES;
		}
		hudFramesUntilRefresh--;
		batch.setProjectionMatrix(camera.combined);
		batch.setColor(Color.WHITE);
		batch.begin();
		font.draw(batch, hudText, 100, font.getLineHeight()*8);
		batch.end();
	}
}
