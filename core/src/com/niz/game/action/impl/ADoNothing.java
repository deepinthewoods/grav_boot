package com.niz.game.action.impl;

import com.niz.game.action.core.LimbAction;
import com.niz.game.component.SpriteAnimation;

public class ADoNothing extends LimbAction {

	@Override
	public int getLimbIndex(SpriteAnimation anim) {
		
		return 0;
	}

	@Override
	public int getGuideLayer(SpriteAnimation anim) {
		
		return 0;
	}

	@Override
	public void update(float dt) {
		
		super.update(dt);
		isFinished = true;
	}


	@Override
	public void onStart() {
		
		super.onStart();
	}

	
	
}
