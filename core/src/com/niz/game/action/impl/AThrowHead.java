package com.niz.game.action.impl;

import com.niz.game.action.core.Action;
import com.niz.game.component.SpriteAnimation;

public class AThrowHead extends AThrow {

	@Override
	public int getLimbIndex(SpriteAnimation anim) {
		
		return anim.head;
	}

	@Override
	public int getGuideLayer(SpriteAnimation anim) {
		
		return -1;
	}

	

}