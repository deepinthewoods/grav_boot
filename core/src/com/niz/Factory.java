package com.niz;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.utils.Array;
import com.niz.component.Map;
import com.niz.component.SelectedPlayer;
import com.niz.system.EntitySerializationSystem;
import com.niz.system.OverworldSystem;
import com.niz.system.WorkerSystem;

public abstract class Factory {

	public WorldDefinition def;

	
	

	


	

	public void save(EngineNiz engine) {
		engine.getSystem(OverworldSystem.class).saveAllNow();;
		engine.getSystem(WorkerSystem.class).saveAllNow();;
		engine.getSystem(EntitySerializationSystem.class).saveAllNow();
	}

	public void loadPlayer(EngineNiz engine, Array<PooledEntity> playerArr){
		engine.getSystem(EntitySerializationSystem.class).loadGame(playerArr);
		//playerArr.add(createCamera(engine));
	}



	public abstract PooledEntity createCamera(EngineNiz engine);



	public abstract void makeLevelSelection(EngineNiz engine);



	public abstract void selected(EngineNiz engine, SelectedPlayer sel, Entity e);


	public abstract void createMapGenerationAgent(PooledEntity e, EngineNiz engine, Map map, int bit, int z) ;


	public abstract Entity generateMob(int z, PlatformerFactory.MobSpawnType type, EngineNiz engine);
}
