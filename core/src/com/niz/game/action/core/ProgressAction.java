package com.niz.game.action.core;

import com.niz.game.system.ProgressBarSystem;

public abstract class ProgressAction extends Action {

	public int progressBarIndex = -1;
	@Override
	public void onEnd() {
        if (progressBarIndex >= 0) {
            parent.engine.getSystem(ProgressBarSystem.class).deregisterProgressBar(progressBarIndex);
            progressBarIndex = -1;
        }
    }
	
	@Override
	public void onStart() {
		// TODO Auto-generated method stub
		
	}
	
}
