package com.niz.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.core.RenderSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.g2d.SpriteBatchN;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.math.Vector3;
import com.badlogic.gdx.utils.BinaryHeap;
import com.niz.Main;
import com.niz.ZoomInput;
import com.niz.component.CameraControl;
import com.niz.component.Light;
import com.niz.component.Position;
import com.niz.component.VectorInput;
import com.niz.observer.Observer;
import com.niz.observer.Subject.Event;

public class LightUpdateSystem extends RenderSystem implements Observer{
	public static final int NUM_LIGHTS = 4;
	public static final int N_LAYERS = 7;

	public static final int BUFFER_SIZE = 512;

	private static final String TAG = "light update system";
    private static final float LIGHT_DIAMETER_MAX_PIXELS = 400;
    private final SpriteBatchN batch;
	private final LightRenderSystem lightRender;

	ComponentMapper<Light> lightM = ComponentMapper.getFor(Light.class);
	ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);

	private ImmutableArray<Entity> lights;
	private final float[] positions = new float[NUM_LIGHTS * 3];
	private final float[] layerData = new float[N_LAYERS * NUM_LIGHTS * 4];
	private ShaderProgram shader;

	private float viewportSize;

	private ImmutableArray<Entity> playerEntities;

	private CameraSystem camSys;

	public float resolutionFactor;


	public LightUpdateSystem(SpriteBatchN batch, LightRenderSystem lightRender) {
		this.batch = batch;
		this.lightRender = lightRender;
	}
	
	private float zoom;


	@Override
	public void addedToEngine(Engine engine) {
		shader = engine.getSystem(ShaderSystem.class).shader;
		lights = engine.getEntitiesFor(Family.all(Light.class, Position.class).get());
		playerEntities = engine.getEntitiesFor(Family.all(CameraControl.class, Position.class).get());
		((EngineNiz) engine).getSubject("resize").add(this);;
		camSys = engine.getSystem(CameraSystem.class);
		((EngineNiz) engine).getSubject("zoom").add(new Observer(){

			@Override
			public void onNotify(Entity e, Event event, Object c) {
				ZoomInput z = (ZoomInput) c;
				zoom = resolutionFactor;
				//Gdx.app.log(TAG, "resolutionFactor: "+resolutionFactor + " Z:" + zoom);
				//zoom = 1f;
				//zoom = (float) Math.sqrt(zoom);
				//zoom = z.zoom;
			}
		});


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

	// Legacy sprite caller still supplies the retired table programs.
	public void setUniformsNew(ShaderProgram unusedCoefficients, boolean zoomOut, ShaderProgram shader,
			ShaderProgram unusedPositions, boolean writeUniforms) {
		uploadLights(shader);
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
				layerData[offset + 3] = light.yOffset[layer];
			}
			count++;
		}
		shader.begin();
		shader.setUniform3fv("LightPos[0]", positions, 0, positions.length);
		shader.setUniform4fv("LayerLight[0]", layerData, 0, layerData.length);
		shader.setUniformi("ActiveLights", count);
		float width = Gdx.graphics.getWidth();
		float height = Gdx.graphics.getHeight();
		shader.setUniformf("InvResolution", 1f / width, 1f / height);
		shader.setUniformf("Aspect", width / height);
		shader.setUniformf("Zoom", zoom);
		shader.end();
	}
	@Override
	public void onNotify(Entity e, Event event, Object c) {
		VectorInput in = (VectorInput) c;
		viewportSize = Math.min(in.v.x, in.v.y);// * .25f;
		resolutionFactor = viewportSize / LIGHT_DIAMETER_MAX_PIXELS;
	}

}
