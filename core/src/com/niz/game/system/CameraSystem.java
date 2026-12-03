package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.niz.game.FrameSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.niz.app.Main;
import com.niz.render.ViewState;
import com.niz.game.component.CameraControl;
import com.niz.game.component.DragController;
import com.niz.game.component.Player;
import com.niz.game.component.Position;
import com.niz.render.Resizable;

public class CameraSystem extends FrameSystem implements Resizable {

	private static final float CAMERA_SPEED = 3.5f;

	private static final float CAMERA_THRESHOLD = 0.3f;

	private static final String TAG = "Camera System";

	private Vector2 target, v = new Vector2();

	private Vector3 vA = new Vector3(), vB = new Vector3();

	OrthographicCamera camera;

	private ImmutableArray<Entity> entities;

	ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);

	private ComponentMapper<CameraControl> camC = ComponentMapper.getFor(CameraControl.class);

	public final ViewState viewState;

	public ParallaxBackgroundSystem parallaxSys;

	private ImmutableArray<Entity> playerEntities;

	private ImmutableArray<Entity> dragEntities;

    public OrthographicCamera adjustedCamera;

	public OrthographicCamera mapDrawCamera;


	private float menuZoom;


	public CameraSystem(ViewState viewState) {
		this.viewState = viewState;
		camera = new OrthographicCamera();
		mapDrawCamera = new OrthographicCamera();
		adjustedCamera = new OrthographicCamera();
	}

//	public boolean zoomedOut;

	@Override
	public void addedToEngine(Engine engine) {
		entities = engine.getEntitiesFor(Family.all(Position.class, CameraControl.class).get());
		dragEntities = engine.getEntitiesFor(Family.all(Position.class, DragController.class).get());

		playerEntities = engine.getEntitiesFor(Family.all(Position.class, Player.class).get());
		super.addedToEngine(engine);

	}

	@Override
	public void removedFromEngine(Engine engine) {
		super.removedFromEngine(engine);
	}

Vector2 tmpV = new Vector2();


	@Override
	public void update(float deltaTime) {
		if (entities.size() == 0) {
			return;
		}
		Entity e = entities.get(0);
		Vector2 pos = posM.get(e).pos;
		Vector2 playerPos = tmpV;

		if (playerEntities.size() == 0){
			if (dragEntities.size() == 0)
				return;
			//if (true) return;
			Vector2 pos2 = posM.get(dragEntities.get(0)).pos;
			vA.set(0,0, 0);
			vB.set(1, 0, 0);
			camera.unproject(vA);
			camera.unproject(vB);
			vA.sub(vB);
			viewState.onePixel = -vA.x;
			viewState.onePixel /= Main.PPM;
			//camera.zoom = pos2.y;
			float camHeight = camera.viewportHeight * camera.zoom * Main.PX;
			camHeight /= 3f;
			//vA is delta

            pos.set(pos2);

            //Gdx.app.log(TAG , "zoomed " +zoom + "  " + camera.position);
            camera.position.set((int)(pos.x*Main.PPM), (Gdx.graphics.getHeight()/4) * menuZoom, 0);//*/
            camera.zoom = menuZoom;
            camera.update();

            // The world is drawn through the zoomed camera into a screen-sized buffer, so zooming
            // out shows more map instead of shrinking a zoom-1 image.
            mapDrawCamera.zoom = camera.zoom;
            mapDrawCamera.position.set(camera.position.x, camera.position.y, 0);
            mapDrawCamera.update();
			//Gdx.app.log(TAG, "drag controller" + camera.zoom);
			return;
		}

		playerPos = posM.get(playerEntities.get(0)).pos;
		pos.set(playerPos);

		//Gdx.app.log(TAG , "zoomed " +zoom + "  " + camera.position);
		camera.position.set((int)(pos.x*Main.PPM), (int)(pos.y*Main.PPM), 0);//*/
		camera.zoom = viewState.zoom;
		camera.update();

		mapDrawCamera.zoom = camera.zoom;
		mapDrawCamera.position.set((int)(pos.x*Main.PPM), (int)(pos.y*Main.PPM), 0);
		mapDrawCamera.update();


	}

	@Override
	public void resize(int width, int height) {
		camera.setToOrtho(false, width, height);
		mapDrawCamera.setToOrtho(false, width, height);
		adjustedCamera.setToOrtho(false, width, height);
		menuZoom = 300f / height;
		Gdx.app.log(TAG, "menuZ " + menuZoom);
	}

}
