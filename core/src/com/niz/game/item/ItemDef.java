package com.niz.game.item;

import com.niz.game.entity.EntityFactory;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.niz.game.system.AutoGibSystem;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.niz.game.action.impl.AItemFall;
import com.niz.render.anim.LayerGuide;
import com.niz.render.SpriteCacheNiz;
import com.niz.world.map.Map;
import com.niz.world.map.MapSystem;

public abstract class ItemDef {
private static final String TAG = "Item def";
public String name;
	public boolean isBlock = false;

	public ItemDef(String string) {
		name = string;
		
	}


public int id;
public String description = "test description"+MathUtils.random(100) + "  and more "+"\nNew Line";
public Array<Doing> doings = new Array<Doing>();

public void doThrow(LayerGuide guide, Entity parent,
		EngineNiz engine, float angle, Item item, int frameIndex, Vector2 basePos) {
	EntityFactory.spawnProjectile(engine, guide, basePos, frameIndex, item, angle);
	
}

static Vector2 tmpV = new Vector2();

public void doPlace(LayerGuide guide, Entity parentE, EngineNiz engine,
		GridPoint2 placeTarget, int itemID, int frameIndex, Vector2 basePos) {}

public long startSlashSensor(LayerGuide guide, Entity e, EngineNiz engine,
		 Vector2 pos, int guideLayer, int limbIndex, int itemID) {
	return EntityFactory.spawnSlashSensor(engine, guideLayer, limbIndex, itemID);
}

public void doDestroy(LayerGuide guide, Entity e, EngineNiz engine,
		GridPoint2 placeTarget, int iid, int i, Vector2 pos) {
	MapSystem map = engine.getSystem(MapSystem.class);
	Map mapc = map.getMapFor(placeTarget.x, placeTarget.y);
	if (mapc != null) {
		int b = mapc.get(placeTarget.x, placeTarget.y);
		mapc.set(placeTarget.x, placeTarget.y, 0);
		//Gdx.app.log(TAG, "destroy"+b);
		Sprite s = SpriteCacheNiz.findSprite(b & Map.TILE_MASK);
		AutoGibSystem gibSys = engine.getSystem(AutoGibSystem.class);
		gibSys.makeGibs(s, false, tmpV.set(placeTarget.x, placeTarget.y).sub(.5f, .5f), true, AItemFall.class, b, (int) (e.getId() + engine.tick));
	}
}

}
