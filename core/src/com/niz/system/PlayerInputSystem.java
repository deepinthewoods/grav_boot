package com.niz.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.core.RenderSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.math.Vector2;
import com.niz.Input;
import com.niz.component.Control;
import com.niz.component.Player;
import com.niz.component.Inventory;
import com.niz.game.events.AimArrow;

public class PlayerInputSystem extends RenderSystem {
	ComponentMapper<Control> conC = ComponentMapper.getFor(Control.class);
	private ImmutableArray<Entity> entities;
	private EngineNiz engine;
	private ZoomSystem zoomSystem;

	@SuppressWarnings("unchecked")
	@Override
	public void addedToEngine(Engine engine) {
		entities = engine.getEntitiesFor(Family.all(Control.class, Player.class).get());
		this.engine = (EngineNiz) engine;

		zoomSystem = engine.getSystem(ZoomSystem.class);

	}

	@Override
	public void update(float deltaTime) {
		if (entities.size() == 0) return;
		Entity e = entities.get(0);
		Control con = conC.get(e);
		
		if (con.pressed[Input.SCREEN_TOUCH]){
			
			Inventory inv = e.getComponent(Inventory.class);
			engine.events.aimArrow.dispatch(new AimArrow(con.rotation.x, con.rotation.y, inv.getActiveDoing(inv.activeLimb).arrowType));
			
			
			
		}
		super.update(deltaTime);
	}

	public void pinch(float x1, float y1, float x2, float y2, float distance) {
		if (entities.size() == 0 || distance <= 0) return;
		if (oldInitial1.x != x1 || oldInitial1.y != y1 || oldInitial2.x != x2 || oldInitial2.y != y2) zoomDist = distance;
		zoomSystem.scaleBy(zoomDist / distance);
		zoomDist = distance;
		oldInitial1.set(x1, y1);
		oldInitial2.set(x2, y2);
	}

	float zoomDist = 1f;
	private final Vector2 oldInitial1 = new Vector2(), oldInitial2 = new Vector2();

}
