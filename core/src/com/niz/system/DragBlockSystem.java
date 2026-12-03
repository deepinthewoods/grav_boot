package com.niz.system;

import com.niz.observer.SubjectKeys;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.math.Vector3;
import com.niz.Main;
import com.niz.component.DragBlock;
import com.niz.component.Position;
import com.niz.component.VectorInput2;
import com.niz.observer.Observer;
import com.niz.observer.Subject.Event;

public class DragBlockSystem extends EntitySystem implements Observer {

	private static final String TAG = "dragblocksystem";
	private EngineNiz engine;
	private ImmutableArray<Entity> entities;
	private CameraSystem camSys;
	ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);

	@Override
	public void addedToEngine(Engine engine) {
		
		this.engine = (EngineNiz) engine;
		entities = engine.getEntitiesFor(Family.all(DragBlock.class, Position.class).get());
		this.engine.getSubject(SubjectKeys.SCREEN).add(this);
		camSys = engine.getSystem(CameraSystem.class);
	}

	@Override
	public void removedFromEngine(Engine engine) {
		this.engine.getSubject(SubjectKeys.SCREEN).remove(this);
		super.removedFromEngine(engine);
	}
	private Vector3 screenCoordsA = new Vector3();
	private Vector3 screenCoordsB = new Vector3();


	@Override
	public void onNotify(Entity be, Event event, Object c) {
		if (event == Event.DRAG_SCREEN){
			VectorInput2 v = (VectorInput2) c;
			screenCoordsB.set(v.v.x, v.v.y, 0);
			screenCoordsA.set(0,0,0);
			camSys.adjustedCamera.unproject(screenCoordsA );
			camSys.adjustedCamera.unproject(screenCoordsB );
			screenCoordsB.sub(screenCoordsA).scl(Main.PX);
			//Gdx.app.log(TAG, "delta v in m " + screenCoordsB + " from " + v.v.x + " , " + v.v.y);;
			if (entities.size() == 0) return;
			for (Entity e : entities){
				posM.get(e).pos.sub(screenCoordsB.x, screenCoordsB.y);
			}
		}
	}

}
