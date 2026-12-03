package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.math.Vector3;
import com.niz.app.Main;
import com.niz.game.component.DragBlock;
import com.niz.game.component.Position;

public class DragBlockSystem extends EntitySystem {

	private static final String TAG = "dragblocksystem";
	private EngineNiz engine;
	private ImmutableArray<Entity> entities;
	private CameraSystem camSys;
	ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);

	@Override
	public void addedToEngine(Engine engine) {
		
		this.engine = (EngineNiz) engine;
		entities = engine.getEntitiesFor(Family.all(DragBlock.class, Position.class).get());
		camSys = engine.getSystem(CameraSystem.class);
	}

	@Override
	public void removedFromEngine(Engine engine) {
		super.removedFromEngine(engine);
	}
	private Vector3 screenCoordsA = new Vector3();
	private Vector3 screenCoordsB = new Vector3();


	public void drag(float dx, float dy) {
			screenCoordsB.set(dx, dy, 0);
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
