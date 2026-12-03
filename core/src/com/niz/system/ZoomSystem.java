package com.niz.system;

import com.niz.observer.SubjectKeys;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.RenderSystem;
import com.badlogic.gdx.Gdx;
import com.niz.Main;
import com.niz.ZoomInput;
import com.niz.observer.Observer;
import com.niz.observer.Subject;
import com.niz.observer.Subject.Event;

public class ZoomSystem extends RenderSystem implements Observer {

	private static final float ZOOM_DETENT_MAX = 1.3f;
	private Subject zoomNotifier;

	@Override
	public void addedToEngine(Engine engine) {
		// TODO Auto-generated method stub
		super.addedToEngine(engine);
		((EngineNiz) engine).getSubject(SubjectKeys.ZOOM_INPUT).add(this);
        zoomNotifier = ((EngineNiz) engine).getSubject(SubjectKeys.ZOOM);
	}

	@Override
	public void removedFromEngine(Engine engine) {
		// TODO Auto-generated method stub
		super.removedFromEngine(engine);
	}

	@Override
	public void update(float deltaTime) {
		//if (zoom < ParallaxBackgroundSystem.ZOOM_OUT_MAX)
		float avAmount = 5f;
		zoomAv *= 10;
		zoomAv += zoom;
		zoomAv /= 11;

		//zoomAv /= avAmount;

		//Gdx.app.log("zoom", ""+zoomAv + "  / " + ParallaxBackgroundSystem.ZOOM_OUT_MAX + "  ( " + zoom);
		data.zoom = zoomAv;
		zoomNotifier.notify(null, null, data);
	}
	ZoomInput data = new ZoomInput();
	private float zoom = 1f, zoomAv = 1f;
	@Override
	public void onNotify(Entity e, Event event, Object c) {
		ZoomInput z = (ZoomInput) c;
		if (!Float.isNaN(z.zoom)){
			// B17: clamp to [1, map-width-based max]. ZOOM_OUT_MAX is computed by
			// ParallaxBackgroundSystem; fall back to the detent until it is known.
			float max = Math.max(ZOOM_DETENT_MAX, ParallaxBackgroundSystem.ZOOM_OUT_MAX);
			zoom = Math.max(1f, Math.min(max, zoom * z.zoom));
		}
	}
	
	

}
