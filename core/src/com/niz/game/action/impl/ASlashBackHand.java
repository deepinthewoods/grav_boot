package com.niz.game.action.impl;

import com.niz.game.action.core.LimbAction;
import com.niz.game.component.Race;
import com.niz.game.component.SpriteAnimation;

public class ASlashBackHand extends ASlash {

	

	@Override
	public int getLimbIndex(SpriteAnimation anim) {
		
		return anim.back_arm;
	}

	@Override
	public int getGuideLayer(SpriteAnimation anim) {
		
		return anim.hand_back_g;
	}

}
