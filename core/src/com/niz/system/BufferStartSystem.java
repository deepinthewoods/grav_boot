package com.niz.system;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.core.IDisposeable;
import com.badlogic.ashley.core.RenderSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Pixmap.Format;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.math.Vector3;
import com.niz.component.Light;
import com.niz.render.Resizable;

public class BufferStartSystem extends RenderSystem implements Resizable, IDisposeable{
	//public static int BUFFER_SIZE = 256;
	private static final String TAG = "buffer start system";
	private FrameBuffer buffer;
	public FrameBuffer currentBuffer;

	private ImmutableArray<Entity> lights;
	public boolean disabled = false;
	public boolean hasStarted;
	private float viewportHeight;

	public BufferStartSystem() {
		resize(Gdx.graphics.getWidth(), Gdx.graphics.getHeight());
	}

	private CameraSystem camSys;
	@Override
	public void addedToEngine(Engine engine) {
		lights = engine.getEntitiesFor(Family.all(Light.class).get());
		camSys = engine.getSystem(CameraSystem.class);
		//disabled = true;
	}

	@Override
	public void removedFromEngine(Engine engine) {
		// TODO Auto-generated method stub
		super.removedFromEngine(engine);
	}
	Vector3 tmpV = new Vector3();
	private float viewportWidth;
	@Override
	public void update(float deltaTime) {
		currentBuffer = buffer;

		hasStarted = true;
		//tmpV.set(camSys.camera.position);
//		camera.setToOrtho(false, viewportWidth, (int)(viewportHeight));
//		camera.position.set(tmpV);
//		camera.update();
//		camSys.adjustedCamera.position.set(tmpV);
//		camSys.adjustedCamera.zoom = camera.zoom;
//		camSys.adjustedCamera.update();
		if (disabled){
			hasStarted = false;
			return;
		}

		currentBuffer.begin();
//		if (!camSys.zoomedOut){
			Gdx.gl.glClearColor(0f, 0f, 0f, 0f);
			Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
			//Gdx.app.log(TAG, "buffer start");
//		}
		currentBuffer.end();

	}
	@Override
	public void resize(int width, int height) {
		if (width > 0 && height > 0 && (viewportWidth != width || viewportHeight != height)){
			viewportWidth = width;// * .25f;
			viewportHeight = height;
			if (buffer != null){
				buffer.dispose();
			}
			buffer = new FrameBuffer(Format.RGBA8888, (int) viewportWidth, (int) viewportHeight, false);
			currentBuffer = buffer;
			Texture tex =  buffer.getColorBufferTexture();
			tex.setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
		}
		
	}
	@Override
	public void dispose() {
		buffer.dispose();
	}

//	shader.setUniformf("LightPos[0]", LIGHT_POS);
//	shader.setUniformi("u_texture", 0);
//	shader.setUniformi("u_normals", 1); //GL_TEXTURE1
//	shader.setUniformf("LightColor[0]", LIGHT_COLOR.x, LIGHT_COLOR.y, LIGHT_COLOR.z, LIGHT_INTENSITY);
//	//shader.s
//	shader.setUniformf("AmbientColor", AMBIENT_COLOR.x, AMBIENT_COLOR.y, AMBIENT_COLOR.z, AMBIENT_INTENSITY);
//	shader.setUniformf("Falloff[0]", FALLOFF);
}
