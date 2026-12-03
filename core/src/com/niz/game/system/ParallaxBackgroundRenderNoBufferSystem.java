package com.niz.game.system;

import com.badlogic.ashley.core.Engine;
import com.niz.game.FrameSystem;

public class ParallaxBackgroundRenderNoBufferSystem extends FrameSystem {
private CameraSystem cameraSystem;
public ParallaxBackgroundSystem par;
@Override
public void addedToEngine(Engine engine) {
	cameraSystem = engine.getSystem(CameraSystem.class);
	super.addedToEngine(engine);
}
@Override
	public void update(float deltaTime) {
		/*if (cameraSystem.zoomedOut){
			par.draw();
		}*/
	}
}
