package com.niz;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.action.ActionList;
import com.niz.actions.ANotRun;
import com.niz.actions.AStand;
import com.niz.component.Control;
import com.niz.component.Physics;
import com.niz.component.Player;
import com.niz.component.Position;
import com.niz.system.*;

final class GameLoop {
	private final GameEngine engine;
	private final InputSystem inputSys = new InputSystem();
	private final ImmutableArray<Entity> playerEntities;
	private float accum;

	GameLoop(GameEngine engine) {
		this.engine = engine;
		inputSys.addedToEngine(engine);
		playerEntities = engine.getEntitiesFor(Family.all(Player.class, Position.class).get());
	}

	void frame(float delta) {
		float deltaTime = delta;
		inputSys.update(deltaTime);
		ActionSystem actionSys = engine.getSystem(ActionSystem.class);
		if (actionSys != null && playerEntities.size() > 0){
			actionSys.updateRender(delta);
			Entity player = playerEntities.get(0);
			Control con = player.getComponent(Control.class);
			ActionList act = player.getComponent(ActionList.class);
			Physics phys = player.getComponent(Physics.class);
			engine.loop.paused = phys.onGround && act.containsAction(AStand.class)
					&& act.containsAction(ANotRun.class) && !con.pressed[Input.JUMP]
					&& !con.pressed[Input.WALK_LEFT] && !con.pressed[Input.WALK_RIGHT]
					&& !engine.loop.unPause;
			engine.loop.unPause = false;
		}
		if (deltaTime > .1f) deltaTime = .1f;

		accum += deltaTime;
		float timeStep = Main.timeStep;
		while (accum > timeStep){
			inputSys.applyTouch();
			engine.tick++;
			accum -= timeStep;
			engine.update(timeStep);
		}
		engine.render(deltaTime);
	}
}
