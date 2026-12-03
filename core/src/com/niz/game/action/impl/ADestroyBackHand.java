package com.niz.game.action.impl;

import com.niz.game.component.SpriteAnimation;

public class ADestroyBackHand extends ADestroy {

	@Override
	public int getLimbIndex(SpriteAnimation anim) {

		return anim.back_arm;
	}

	@Override
	public int getGuideLayer(SpriteAnimation anim) {

		return anim.hand_back_g;
	}

}
