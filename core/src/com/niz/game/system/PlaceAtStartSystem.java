package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import com.niz.game.component.LevelEntrance;
import com.niz.game.component.OnDoor;
import com.niz.game.component.OnMap;
import com.niz.game.component.Physics;
import com.niz.game.component.PlaceAtStartPoint;
import com.niz.game.component.Position;
import com.niz.world.map.Map;
import com.niz.world.map.OverworldSystem;

/**
 * Puts entities carrying a {@link PlaceAtStartPoint} down in the active space once the chunk they need is loaded and
 * its entities are in the engine: the chunk containing the explicit target, or the chunk holding the
 * {@link LevelEntrance} with the requested index (falling back to index 0). It does not wait for the workers to go
 * idle, since streaming keeps them busy.
 */
public class PlaceAtStartSystem extends EntitySystem {

	private static final String TAG = "place at start system";
	private ImmutableArray<Entity> entities;
	private EngineNiz engine;
	private ComponentMapper<PlaceAtStartPoint> placeM;
	private ComponentMapper<Position> posM;
	private ImmutableArray<Entity> startEntities;
	private ComponentMapper<LevelEntrance> entM;
	private ComponentMapper<Physics> physM;
	private ComponentMapper<OnMap> onMapM;
	private final Vector2 spot = new Vector2();

	@Override
	public void addedToEngine(Engine engine) {
		entities = engine.getEntitiesFor(Family.all(PlaceAtStartPoint.class, Position.class).get());
		startEntities = engine.getEntitiesFor(Family.all(Position.class, LevelEntrance.class).get());
		this.engine = (EngineNiz) engine;
		placeM = ComponentMapper.getFor(PlaceAtStartPoint.class);
		posM = ComponentMapper.getFor(Position.class);
		entM = ComponentMapper.getFor(LevelEntrance.class);
		physM = ComponentMapper.getFor(Physics.class);
		onMapM = ComponentMapper.getFor(OnMap.class);
	}

	@Override
	public void update(float deltaTime) {
		if (entities.size() == 0) return;
		OverworldSystem world = engine.getSystem(OverworldSystem.class);
		if (world == null) return;
		// Backwards: placing removes the component, and so the entity from the family.
		for (int i = entities.size() - 1; i >= 0; i--){
			Entity e = entities.get(i);
			PlaceAtStartPoint place = placeM.get(e);
			if (place.delay > 0f){
				place.delay -= deltaTime;
				continue;
			}
			if (!findSpot(world, place)) continue;
			place(world, e);
			e.remove(PlaceAtStartPoint.class);
		}
	}

	/** Fills {@link #spot} with where to put the entity; false while the chunk it needs is not ready. */
	private boolean findSpot(OverworldSystem world, PlaceAtStartPoint place) {
		if (place.hasTarget){
			if (!world.isChunkReadyAt(place.x, place.y)) return false;
			spot.set(place.x, place.y);
			return true;
		}
		Vector2 fallback = null;
		for (int i = 0; i < startEntities.size(); i++){
			Entity entrance = startEntities.get(i);
			Vector2 pos = posM.get(entrance).pos;
			if (!world.isChunkReadyAt(pos.x, pos.y)) continue;
			int index = entM.get(entrance).index;
			if (index == place.index){
				spot.set(pos);
				return true;
			}
			if (index == 0 && fallback == null) fallback = pos;
		}
		// The requested entrance may not exist. That is only certain once the whole space is built.
		if (!world.isSpaceComplete()) return false;
		if (fallback != null){
			Gdx.app.log(TAG, "no entrance with index " + place.index + ", using index 0");
			spot.set(fallback);
		} else {
			Gdx.app.error(TAG, "no entrance in " + world.space() + ", using the middle of the chunk");
			spot.set(world.space().chunkWidth / 2 + .5f, world.space().chunkHeight / 2 + 1.5f);
		}
		return true;
	}

	private void place(OverworldSystem world, Entity e) {
		e.remove(OnDoor.class);
		posM.get(e).pos.set(spot);
		Physics phys = physM.get(e);
		if (phys != null){
			phys.onGround = false;
			phys.vel.set(0, 0);
		} else {
			e.add(engine.createComponent(Physics.class));
		}
		// The bucket change that normally updates this fires only when the traveller crosses a large bucket.
		OnMap onMap = onMapM.get(e);
		Map map = world.getMapFor((int) spot.x, (int) spot.y);
		if (onMap != null && map != null) onMap.map = map;
	}
}
