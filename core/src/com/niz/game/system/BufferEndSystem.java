package com.niz.game.system;

import com.badlogic.ashley.core.Engine;
import com.niz.game.FrameSystem;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.g2d.SpriteBatchN;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.niz.app.Main;
import com.niz.game.component.Light;
import com.niz.world.map.OverworldSystem;

public class BufferEndSystem extends FrameSystem {

	
	private static final String TAG = "buffer end sys";
	float zoom = 1f;
	private MapRenderSystem map;
	private SpriteBatchN batch;
	private BufferStartSystem startBuffer;

	private CameraSystem camSys;
	private LightRenderSystem lightSys;
	private ShaderProgram shader;
	private Texture blankNormalTexture;
	private SpriteAnimationSystem spriteSys;
	private OverworldSystem overworld;
	public BufferEndSystem(SpriteBatchN batch, Texture blankNormalTexture){
		this.batch = batch;
		this.blankNormalTexture = blankNormalTexture;
	}

	@Override
	public void addedToEngine(Engine engine) {
		map = engine.getSystem(MapRenderSystem.class);
		startBuffer = engine.getSystem(BufferStartSystem.class);
        camSys = engine.getSystem(CameraSystem.class);
		lightSys = engine.getSystem(LightRenderSystem.class);
		shader = engine.getSystem(ShaderSystem.class).shader;
		spriteSys = engine.getSystem(SpriteAnimationSystem.class);
		overworld = engine.getSystem(OverworldSystem.class);

	}
	
	@Override
	public void removedFromEngine(Engine engine) {
		// TODO Auto-generated method stub
		super.removedFromEngine(engine);
	}
	
	
	@Override
	public void update(float deltaTime) {
		if (!startBuffer.hasStarted){
			Gdx.app.log(TAG , "no buffer " +zoom);
			return;
		}
		zoom = camSys.camera.zoom;
		batch.setShader(null);
		//startBuffer.currentBuffer.end();
		//Gdx.app.log(TAG , "zoomed " +zoom);

//		if (camSys.zoomedOut && false){


			//spriteSys.drawLowLOD();
//		} else
			{
			//if (true) return;
			float w =  (Gdx.graphics.getWidth() ), h =  (Gdx.graphics.getHeight()  ), max = (Main.ar > 1?Math.max(w,  h):Math.min(w, h));
			batch.getProjectionMatrix().setToOrtho2D(max / 2 - w / 2, max/2+h/2, w,  -h	);

			//batch.getProjectionMatrix().scale(zoom,  zoom,  zoom);
			//batch.getProjectionMatrix().scale(zoom, zoom, 1f);
			batch.getProjectionMatrix().setToOrtho2D(-w/2, -h/2, w,  h	);

			startBuffer.currentBuffer.getColorBufferTexture().setFilter(TextureFilter.Nearest, TextureFilter.Nearest);
			batch.setShader(null);
			// On the surface the map buffer is blended: where it is transparent (open sky) the parallax drawn before it
			// shows through. Elsewhere (dungeons) it replaces the screen, so nothing but the map is ever visible.
			if (overworld != null && overworld.hasSky()) batch.enableBlending();
			else batch.disableBlending();
			batch.begin();
			float dw = w - max;//Gdx.graphics.getWidth();
			float dh = h - max;//Gdx.graphics.getHeight();
			//Gdx.app.log(TAG , "zoomed " +zoom);
			// The buffer already holds the zoomed view (mapDrawCamera carries the zoom).
			w = (int)w;
			h = (int)h;

			batch.draw(startBuffer.currentBuffer.getColorBufferTexture(), -w/2, h/2, w, -h);

			batch.end();

			batch.enableBlending();
			batch.begin();
			//batch.draw(startBuffer.lightDistanceBuffer.getColorBufferTexture(), -w/2, h/2, w, -h);
			batch.end();
		}
		
	}

}