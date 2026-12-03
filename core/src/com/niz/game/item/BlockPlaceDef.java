package com.niz.game.item;

import com.niz.game.entity.EntityFactory;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.Vector2;
import com.niz.render.anim.LayerGuide;

public class BlockPlaceDef extends ItemDef {

	private static final String TAG = "block place item def";
	public int random, blockID = -1;

	public BlockPlaceDef(String string) {
		super(string);
		Doing doPlaceBack = new Doing("place (back hand)", 0, Doing.TYPE_PLACE){
			
		};
		doings.add(doPlaceBack);
		isBlock = true;
	}

	@Override
	public void doPlace(LayerGuide guide, Entity parentE, EngineNiz engine,
			GridPoint2 placeTarget, int itemID, int frameIndex, Vector2 basePos) {
		if (blockID == -1) return;
		EntityFactory.spawnPlacement(engine, guide, basePos, frameIndex, itemID, placeTarget, blockID);
	}
}
