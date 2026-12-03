package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.niz.game.FrameSystem;
import com.badlogic.gdx.utils.Array;
import com.niz.util.Data;
import com.niz.game.action.core.Action;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.core.ProgressAction;
import com.niz.game.entity.EntityFactory;
import com.niz.game.entity.EntityRestorer;

public class WorkerSystem extends FrameSystem {
	ComponentMapper<ActionList> actM = ComponentMapper.getFor(ActionList.class);
	private final Array<Entity> queue = new Array<>();
	private final Array<Array<PooledEntity>> entityAddQueue = new Array<>();
	private Entity current;
	public ProgressBarSystem progressSys;
	private EngineNiz engine;
	private boolean waitToAddEntities = true;
	public boolean allPaused;

	@Override
	public void addedToEngine(Engine engine) {
		this.engine = (EngineNiz) engine;
	}

	@Override
	public void update(float deltaTime) {
		allPaused = current == null && queue.size == 0;
		if (current != null) {
			// Loading and I/O advance one work unit, independent of simulation time.
			ActionList act = actM.get(current);
			act.update(0f);
			if (act.actions.isEmpty()) {
				engine.freeEntity((PooledEntity) current);
				current = null;
			}
		} else if (queue.size > 0) {
			current = queue.removeIndex(0);
		}
		if (!waitToAddEntities || (current == null && queue.size == 0)) {
			waitToAddEntities = false;
			while (entityAddQueue.size > 0) {
				Array<PooledEntity> arr = entityAddQueue.pop();
				for (PooledEntity e : arr) EntityRestorer.publish(engine, e);
				arr.clear();
				Data.entityArrayPool.free(arr);
			}
		}
	}

	public void addWorker(Entity e){
		actM.get(e).engine = engine;
		actM.get(e).inserted(e);
		queue.add(e);
		Action a = actM.get(e).actions.getFirst();
		if (a instanceof ProgressAction){
			ProgressAction p = (ProgressAction) a;
			p.progressBarIndex = progressSys.registerForProgressBar();
		}
		allPaused = false;
		//Gdx.app.log(TAG, "add worker");

	}
	
	

	public void saveAllNow() {
		//process all pending workers
		while (queue.size > 0) {
			Entity w = queue.pop();
			ActionList act = actM.get(w);
			//Gdx.app.log(TAG,  "finishing queued workers");
			while (!act.actions.isEmpty()){
				act.update(0f);
			}
		}
	}

	public void addWorker(ProgressAction action) {
		allPaused = false;
		addWorker(EntityFactory.worker(engine, action));
	}

	public void addEntities(Array<PooledEntity> arr) {
		entityAddQueue.add(arr);
	}

	public void setWaitToAddEntities(boolean wait) {
		waitToAddEntities = wait;
	}
}
