package com.niz.game.action.impl;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.IntArray;
import com.niz.util.Data;
import com.niz.game.action.core.Action;
import com.niz.render.anim.AnimationContainer;
import com.niz.render.anim.Animations;
import com.niz.game.component.Body;
import com.niz.game.component.Control;
import com.niz.game.component.MovementData;
import com.niz.game.component.OnMap;
import com.niz.game.component.Physics;
import com.niz.game.component.Position;
import com.niz.game.component.SpriteAnimation;

public class ATailControl extends Action {
	private static final String TAG = "tiaal contorl action";
	private static ComponentMapper<Physics> physM = ComponentMapper.getFor(Physics.class);
	private static ComponentMapper<Control> controlM = ComponentMapper.getFor(Control.class);
	private static ComponentMapper<MovementData> moveM = ComponentMapper.getFor(MovementData.class);
	private static ComponentMapper<Body> bodyM = ComponentMapper.getFor(Body.class);
	private static ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);
	private static ComponentMapper<OnMap> onMapM = ComponentMapper.getFor(OnMap.class);
	private static  ComponentMapper<SpriteAnimation> animM = ComponentMapper.getFor(SpriteAnimation.class);
	@Override
	public void update(float dt) {
		
	}

	@Override
	public void onEnd() {
	}

	@Override
	public void onStart() {
		
		
	}

}
