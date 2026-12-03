package com.niz.game.action.impl;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.gdx.utils.Pools;
import com.niz.game.action.core.Action;
import com.niz.game.component.Physics;

public class AGibStatic extends Action {
	private static ComponentMapper<Physics> physM = ComponentMapper.getFor(Physics.class);

	@Override
	public void update(float dt) {
		AGibMoving act = Pools.obtain(AGibMoving.class);
		addBeforeMe(act);
		Physics phys = parent.engine.createComponent(Physics.class);
		
		parent.e.add(phys);
		isFinished = true;
	}

	@Override
	public void onEnd() {
		
	}

	@Override
	public void onStart() {
		
	}

}
