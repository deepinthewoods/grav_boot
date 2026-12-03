package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntityListener;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.action.core.ActionList;


public class ActionSystem extends EntitySystem implements EntityListener{
	private static final String TAG = "action system";
	ComponentMapper<ActionList> actionMap = ComponentMapper.getFor(ActionList.class);
	private ImmutableArray<Entity> entities;
	private EngineNiz engine;

	@Override
	public void addedToEngine(Engine engine) {
		entities = engine.getEntitiesFor(Family.all(ActionList.class).get());
		
		engine.addEntityListener(Family.all(ActionList.class).get(), this);
		this.engine = (EngineNiz) engine;
	}
	@Override
	public void removedFromEngine(Engine engine) {
		
	}
	
	@Override
	public void update(float deltaTime) {
        for (int i = 0, s = entities.size(); i < s; i++) {
          
            ActionList actionC = actionMap.get(entities.get(i));
    		actionC.update(deltaTime);
        }
	}
	
	@Override
	public void entityAdded(Entity e) {
		ActionList actionC = actionMap.get(e);
		if (actionC == null) return;
        actionC.engine = engine;
        actionC.inserted(e);
		
	}
	
	@Override
	public void entityRemoved(Entity e) {

	}
	public void updateRender(float deltaTime) {
        for (int i = 0, s = entities.size(); i < s; i++) {
          
            ActionList actionC = actionMap.get(entities.get(i));
    		actionC.updateRender(deltaTime);
        }
	}
	
	
	

}
