package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.niz.game.FrameSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatchN;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.BinaryHeap;
import com.niz.app.Main;
import com.niz.game.component.CameraControl;
import com.niz.game.component.Light;
import com.niz.game.component.Position;
import com.niz.world.map.OverworldSystem;

public class LightUpdateSystem extends FrameSystem {
	public static final int NUM_LIGHTS = 4;
	public static final int N_LAYERS = 7;

	public static final int BUFFER_SIZE = 512;

	private static final String TAG = "light update system";
    private static final float LIGHT_DIAMETER_MAX_PIXELS = 400;
    /** How bright the sky lights the surface (the shader's light scale: 1 is the brightest toon step). */
    private static final float SKY_LIGHT = .9f;
    /** Debug override of {@link #SKY_LIGHT} (the bridge's /sky route); negative means none. */
    public static float skyLightOverride = -1f;
    private final SpriteBatchN batch;
	private final LightRenderSystem lightRender;

	ComponentMapper<Light> lightM = ComponentMapper.getFor(Light.class);
	ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);

	private ImmutableArray<Entity> lights;
	private final float[] positions = new float[NUM_LIGHTS * 3];
	private final float[] layerData = new float[N_LAYERS * NUM_LIGHTS * 4];
	private ShaderProgram shader;


	private ImmutableArray<Entity> playerEntities;

	private CameraSystem camSys;
	private OverworldSystem overworld;



	public LightUpdateSystem(SpriteBatchN batch, LightRenderSystem lightRender) {
		this.batch = batch;
		this.lightRender = lightRender;
	}



	@Override
	public void addedToEngine(Engine engine) {
		shader = engine.getSystem(ShaderSystem.class).shader;
		lights = engine.getEntitiesFor(Family.all(Light.class, Position.class).get());
		playerEntities = engine.getEntitiesFor(Family.all(CameraControl.class, Position.class).get());
		camSys = engine.getSystem(CameraSystem.class);
		overworld = engine.getSystem(OverworldSystem.class);

	}

	@Override
	public void removedFromEngine(Engine engine) {
		super.removedFromEngine(engine);
	}
	BinaryHeap<Light> heap = new BinaryHeap<Light>(16, false);
	
	@Override
	public void update(float deltaTime){

		if (shader == null) return;
		//shader.begin();
		
		heap.clear();
		if (playerEntities.size() == 0){
			//Gdx.app.log(TAG,  "skip lights");
			return;
		}
		Entity player = playerEntities.first();
		Vector2 playerPos;// = posM.get(player).pos;
		
		playerPos = posM.get(player).pos;
		OrthographicCamera cam = camSys.mapDrawCamera;
		
		//if (camSys.zoomedOut) cam = zoomOutCamera;
		
		int w = Gdx.graphics.getWidth();
		int h = Gdx.graphics.getHeight();
		//shader.end();
		
		for (int i = 0; i < lights.size(); i++){
			Entity e = lights.get(i);
			Vector2 pos = posM.get(e).pos;
			Light light = lightM.get(e);
			v.set(pos.x, pos.y, 0).scl(Main.PPM);
			cam.project(v);
			
			v.x /= w;
			v.y /= h;
			//if (camSys.zoomedOut) v.y = 1f - v.y;
		//	Gdx.app.log(TAG, "light "+v + " dist " + playerPos.dst2(pos));
			light.position.set(v.x, v.y, 0);
			heap.add(light, playerPos.dst2(pos));
			
			light.isOn = false;
		}
		
		for (int i = 0; i < NUM_LIGHTS; i++){
			if (heap.size == 0){
				break;
			}
			Light l = heap.pop();
			//Gdx.app.log(TAG,  "heap " + l.getValue() + " / " + heap.size + l.position);
			
			l.isOn = true;
		}


	}
	
	Vector3 v = new Vector3();
	public void setUniforms(int layer, ShaderProgram shader) {
	}

	public void uploadLights(ShaderProgram shader) {
		int count = 0;
		for (int i = 0; playerEntities.size() > 0 && i < lights.size() && count < NUM_LIGHTS; i++) {
			Light light = lightM.get(lights.get(i));
			if (!light.isOn) continue;
			int pos = count * 3;
			positions[pos] = light.position.x;
			positions[pos + 1] = light.position.y;
			positions[pos + 2] = light.position.z;
			for (int layer = 0; layer < N_LAYERS; layer++) {
				int offset = (layer * NUM_LIGHTS + count) * 4;
				// The old table divided y and z by 10 and 50, then undid that in GLSL.
				Vector3 falloff = light.falloff[layer];
				layerData[offset] = falloff.x;
				layerData[offset + 1] = falloff.y;
				layerData[offset + 2] = falloff.z;
				// Height is in screen-normalised units like the x/y deltas, so it scales with zoom too.
				layerData[offset + 3] = light.yOffset[layer] / camSys.mapDrawCamera.zoom;
			}
			count++;
		}
		shader.begin();
		shader.setUniform3fv("LightPos[0]", positions, 0, positions.length);
		shader.setUniform4fv("LayerLight[0]", layerData, 0, layerData.length);
		shader.setUniformi("ActiveLights", count);
		float width = camSys.viewState.width;
		float height = camSys.viewState.height;
		shader.setUniformf("InvResolution", 1f / width, 1f / height);
		shader.setUniformf("Aspect", width / height);
		// Scale by camera zoom so a light keeps its world-space radius when zoomed.
		shader.setUniformf("Zoom", Math.min(width, height) * camSys.mapDrawCamera.zoom / LIGHT_DIAMETER_MAX_PIXELS);
		// Daylight: only in a space with a sky. Characters get as much of it as the player stands in.
		float sky = 0f, spriteSky = 0f;
		if (overworld != null && overworld.hasSky()) {
			sky = skyLightOverride >= 0f ? skyLightOverride : SKY_LIGHT;
			if (playerEntities.size() > 0) {
				Vector2 p = posM.get(playerEntities.first()).pos;
				spriteSky = sky * overworld.skyLevel(null, MathUtils.floor(p.x), MathUtils.floor(p.y)) / OverworldSystem.SKY_LEVELS;
			}
		}
		shader.setUniformf("SkyLight", sky);
		shader.setUniformf("SpriteSky", spriteSky);
		shader.end();
	}
}
