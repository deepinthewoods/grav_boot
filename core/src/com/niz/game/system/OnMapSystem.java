package com.niz.game.system;

import com.niz.world.map.OverworldSystem;

import com.niz.game.GameEngine;
import com.badlogic.ashley.signals.Listener;
import com.niz.game.events.LargeBucketChanged;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntityListener;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.component.Buckets;
import com.niz.world.map.Map;
import com.niz.game.component.OnMap;
import com.niz.game.component.Position;

public class OnMapSystem extends EntitySystem implements EntityListener {

	private static final String TAG = "onmap system,";
	private Family family;
	private ImmutableArray<Entity> entities;
	private ComponentMapper<OnMap> mapM;
	public OverworldSystem overworld;
	private Map emptyMap;
	private BucketSystem bucketSystem;
	private ComponentMapper<Buckets> bucketM;
	private ComponentMapper<Position> posM;
	private GameEngine engine;
	@Override
	public void addedToEngine(Engine engine) {
		family = Family.one(OnMap.class).get();
		entities = engine.getEntitiesFor(family);
		mapM = ComponentMapper.getFor(OnMap.class);
		bucketM = ComponentMapper.getFor(Buckets.class);
		posM = ComponentMapper.getFor(Position.class);
		
		bucketSystem = engine.getSystem(BucketSystem.class);
		((GameEngine)engine).events.largeBucketChanged.add(bucketListener);
        emptyMap = ((EngineNiz)engine).createComponent(Map.class).size(1, 1);
		engine.addEntityListener(this);
		this.engine = (GameEngine) engine;
		

	}

	@Override
	public void removedFromEngine(Engine engine) {
		this.engine.events.largeBucketChanged.remove(bucketListener);
		engine.removeEntityListener(this);
		super.removedFromEngine(engine);
	}

	@Override
	public void update(float deltaTime) {
		//Gdx.app.log(TAG,  "update");
		for (int i = 0; i < entities.size(); i++){
			Entity e = entities.get(i);
			OnMap onMap = mapM.get(e);
			if (onMap.map == null){
				onMap.map = emptyMap;
			}
			
		}
	}

	private final Listener<LargeBucketChanged> bucketListener = (signal, change) -> {
		Entity entity = engine.getEntity(change.entityId());
		if (entity != null) updateMap(entity, change.x(), change.y());
	};

	private void updateMap(Entity e, float x, float y) {
		OnMap onMap = mapM.get(e);
		if (onMap == null) return;
		onMap.map = overworld.getMapFor((int)x, (int)y);
		//Gdx.app.log(TAG, "init onmap"+(onMap.map == null) + overworld.size()+"  " + engine.tick);
		if (onMap.map == null){
			onMap.map = emptyMap;
			//Gdx.app.log(TAG, "empty map");
		}// else Gdx.app.log(TAG, "moved map"+onMap.map.offset + " " + engine.tick);//+bucket.x + ","+bucket.y);
	}

	@Override
	public void entityAdded(Entity entity) {
		if (mapM.get(entity) == null) return;
		Position pos = posM.get(entity);
		updateMap(entity, pos.pos.x, pos.pos.y);
	}

	@Override
	public void entityRemoved(Entity entity) {
	}

	

}
