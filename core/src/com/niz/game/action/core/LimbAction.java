package com.niz.game.action.core;

import com.niz.game.component.SpriteAnimation;
import com.niz.game.component.Race;

public abstract class LimbAction extends Action {
	public int limb;
    private boolean reserved;

    public void reserve(Race race, int limb) {
        this.limb = limb;
        race.limbTotals[limb]++;
        reserved = true;
    }

	@Override
	public void update(float dt) {
	}

	@Override
	public void onEnd() {
        if (reserved) {
            Race race = parent.e.getComponent(Race.class);
            if (race != null) race.limbTotals[limb]--;
            reserved = false;
        }
	}

	@Override
	public void onStart() {
	}

	public int getLanes() {
		
		return 0;
	}
	
	public abstract int getLimbIndex(SpriteAnimation anim);

	public abstract int getGuideLayer(SpriteAnimation anim);
	
}
