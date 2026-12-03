package com.niz.world.persistence;

import com.niz.game.entity.EntityRestorer;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;
import com.niz.util.Data;
import com.niz.world.WorldDefinition;
import com.niz.game.action.core.ProgressAction;
import com.niz.world.map.Map;
import com.niz.game.component.TransientComponent;
import com.niz.game.system.ProgressBarSystem;
import com.niz.game.system.WorkerSystem;

public class ALoadEntities extends ProgressAction {

	private static final String TAG = "load entities action";
	public int bit;
	public Map map;
	public WorldDefinition def;
	Array<PooledEntity> entities;
	ComponentMapper<TransientComponent>transientM = ComponentMapper.getFor(TransientComponent.class);

	@Override
	public void update(float dt) {
		//PooledEntity e = entities.get(progress++);
		
		if (input.eof()){
			isFinished = true;
			return;
		}
		
		
		entities.add(EntityRestorer.read(input, kryo, parent.engine));
			
		
		
		float progressDelta = progress / (float)entityTotal;
		progressSys.setProgressBar(progressBarIndex, progressDelta * .5f + .5f);
		
		progress++;
	}

	@Override
	public void onEnd() {
        if (!hasStarted()) {
            super.onEnd();
            return;
        }
		input.close();
		//entities.clear();
		Data.kryoPool.release(kryo);
		progressSys.deregisterProgressBar(progressBarIndex);
		parent.engine.getSystem(WorkerSystem.class).addEntities(entities);
	}
	Input input = new Input(ASaveEntities.BUFFER_SIZE);
	private Kryo kryo;
	private FileHandle file;
	private int progress;
	private ProgressBarSystem progressSys;
	private int entityTotal;

	@Override
	public void onStart() {
		entities = Data.entityArrayPool.obtain();
		progress = 0;
		file = def.folder.child("entities"+bit);
		input.setInputStream(file.read());
		kryo = Data.kryoPool.borrow();
		progressSys = parent.engine.getSystem(ProgressBarSystem.class);
		entityTotal = input.readInt();
		
		
	}

}
