package com.niz.app;

import com.niz.game.FixedStep;
import com.niz.game.GameEngine;
import com.niz.game.Input;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.impl.ANotRun;
import com.niz.game.action.impl.AStand;
import com.niz.game.component.Control;
import com.niz.game.component.Physics;
import com.niz.game.component.Player;
import com.niz.game.component.Position;
import com.niz.game.system.*;

final class GameLoop {
	private final GameEngine engine;
	private final InputSystem inputSys = new InputSystem();
	private final ImmutableArray<Entity> playerEntities;
	private final FixedStep fixedStep;

	GameLoop(GameEngine engine) {
		this.engine = engine;
		fixedStep = new FixedStep(engine);
		inputSys.addedToEngine(engine);
		playerEntities = engine.getEntitiesFor(Family.all(Player.class, Position.class).get());
	}

	void frame(float delta) {
		float deltaTime = delta;
		inputSys.update(deltaTime);
		ActionSystem actionSys = engine.getSystem(ActionSystem.class);
		if (actionSys != null && playerEntities.size() > 0){
			actionSys.updateRender(delta);
			// LineBatchSystem draws the idle indicator from the state at frame start.
			updatePauseIndicator();
		}
		if (deltaTime > .1f) deltaTime = .1f;

		// Holds the ticks (not the rendering, the UI or the world jobs) while chunks near the players are missing.
		fixedStep.advance(deltaTime, Main.timeStep, inputSys::applyTouch);
		engine.render(deltaTime);
	}

	private void updatePauseIndicator() {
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
}
