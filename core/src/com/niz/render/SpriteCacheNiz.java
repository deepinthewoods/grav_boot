/*******************************************************************************
 * Copyright 2011 See AUTHORS file.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *   http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 ******************************************************************************/

package com.niz.render;

import com.badlogic.gdx.graphics.g2d.SpriteBatchN;

import com.badlogic.gdx.Application.ApplicationType;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.glutils.FrameBuffer;
import com.badlogic.gdx.graphics.glutils.ShaderProgram;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.niz.world.blocks.BlockDefinition;
import com.niz.util.Data;
import com.niz.app.Main;
import com.niz.game.component.Light;
import com.niz.world.map.Map;
import com.niz.game.system.MapRenderSystem;
import com.niz.world.map.MapSystem;
import com.niz.game.system.SpriteAnimationSystem;

import java.util.Arrays;

import static com.badlogic.gdx.graphics.Pixmap.Format.RGBA8888;

public class SpriteCacheNiz {
	private static final String TAG = "sprite cache";
	private static final String SPRITE_FILENAME_PREFIX = "diff/tile";
	private static final int CHUNK_PIXELS = MapRenderSystem.RENDER_SIZE * Main.PPM;
	private static final long CHUNK_BYTES = 4L * CHUNK_PIXELS * CHUNK_PIXELS;
	private static final long ANDROID_BUDGET = 48L << 20;
	private static final long DESKTOP_BUDGET = 64L << 20;
	private final long budget = Gdx.app.getType() == ApplicationType.Android ? ANDROID_BUDGET : DESKTOP_BUDGET;

	private static final Sprite[] sprites = new Sprite[34*512];
	private static Texture atlasTexture;
	private static TextureAtlas atlas;
	public final ShaderProgram cacheShader = createDefaultShader();
	private final Matrix4 mat = new Matrix4();
	private final Array<Chunk> chunks = new Array<Chunk>();
	private long frame;

	private static class Chunk {
		final FrameBuffer buffer = new FrameBuffer(RGBA8888, CHUNK_PIXELS, CHUNK_PIXELS, false);
		Map map;
		int index;
		long lastSeen;
		Texture renderedTexture;
	}

	public void beginFrame() {
		frame++;
	}

	private Chunk find(Map map, int index) {
		for (int i = chunks.size - 1; i >= 0; i--) {
			Chunk chunk = chunks.get(i);
			if (chunk.map == map && chunk.index == index) return chunk;
		}
		return null;
	}

	/** Returns a new instance of the default shader used by SpriteBatch for GL2 when no shader is specified. */
	static public ShaderProgram createDefaultShader () {
		String vertexShader = "attribute vec4 " + ShaderProgram.POSITION_ATTRIBUTE + ";\n" //
				+ "attribute vec4 " + ShaderProgram.COLOR_ATTRIBUTE + ";\n" //
				+ "attribute vec2 " + ShaderProgram.TEXCOORD_ATTRIBUTE + "0;\n" //
				+ "uniform mat4 u_projTrans;\n" //
				+ "varying vec4 v_color;\n" //
				+ "varying vec2 v_texCoords;\n" //
				+ "\n" //
				+ "void main()\n" //
				+ "{\n" //
				+ "   v_color = " + ShaderProgram.COLOR_ATTRIBUTE + ";\n" //
				+ "   v_color.a = v_color.a * (255.0/254.0);\n" //
				+ "   v_texCoords = " + ShaderProgram.TEXCOORD_ATTRIBUTE + "0;\n" //
				+ "   gl_Position =  u_projTrans * " + ShaderProgram.POSITION_ATTRIBUTE + ";\n" //
				+ "}\n";
		String fragmentShader = "#ifdef GL_ES\n" //
				+ "#define LOWP lowp\n" //
				+ "precision mediump float;\n" //
				+ "#else\n" //
				+ "#define LOWP \n" //
				+ "#endif\n" //
				+ "varying LOWP vec4 v_color;\n" //
				+ "varying vec2 v_texCoords;\n" //
				+ "uniform sampler2D u_texture;\n" //
				+ "void main()\n"//
				+ "{\n" //
				+ "  vec4 diff = texture2D(u_texture, v_texCoords);  \n"
				+ "  gl_FragColor = vec4(diff.rg, v_color.r, diff.a);\n" //
				+ "}";

		ShaderProgram shader = new ShaderProgram(vertexShader, fragmentShader);
		if (shader.isCompiled() == false) throw new IllegalArgumentException("Error compiling shader: " + shader.getLog());
		return shader;
	}

	private int chunkIndex(Map map, int x, int y, int xOffset) {
		x -= map.offset.x/MapRenderSystem.RENDER_SIZE;
		y -= map.offset.y/MapRenderSystem.RENDER_SIZE;
		int wy =  y;//(int) (y -( map.offset.y/MapRenderSystem.RENDER_SIZE));
		int wx =  x;//(int) (x -( map.offset.x/MapRenderSystem.RENDER_SIZE));
		wx += xOffset / (MapRenderSystem.RENDER_SIZE * Main.PPM);
		int v = map.width / MapRenderSystem.RENDER_SIZE;
		if (map.wrapsRender) wx = ((wx % v) + v) % v;
		if (wy < 0 || wy >= map.height / MapRenderSystem.RENDER_SIZE || wx < 0 || wx >= v) return -1;
		return wy + wx * (map.width / MapRenderSystem.RENDER_SIZE);
	}

	public void draw(Map map, int x, int y, OrthographicCamera camera, ShaderProgram shader, int xOffset,
			SpriteBatchN batch, FrameBuffer indexBuffer, Texture atlasTexture) {
		Chunk chunk = find(map, chunkIndex(map, x, y, xOffset));
		if (chunk == null || chunk.renderedTexture != chunk.buffer.getColorBufferTexture()) return;
		x -= map.offset.x/MapRenderSystem.RENDER_SIZE;
		y -= map.offset.y/MapRenderSystem.RENDER_SIZE;
		mat.set(camera.combined);
		mat.translate(Main.PPM*(x)*(MapRenderSystem.RENDER_SIZE) +map.offset.x*Main.PPM, Main.PPM*(y)*(MapRenderSystem.RENDER_SIZE)+map.offset.y*Main.PPM, 0);
		mat.translate(xOffset, 0, 0);
		map.renderMatrix.set(mat);

		batch.setProjectionMatrix(mat);
		batch.begin();
		indexBuffer.getColorBufferTexture().bind(1);
		shader.setUniformi("u_index_texture", 1);
		atlasTexture.bind(0);
		shader.setUniformi("u_texture", 0);

		//lights.setUniforms(Light.MAP_BACK_LAYER, shader);
		Texture tex = chunk.renderedTexture;

		batch.draw(tex, 0, tex.getHeight(), tex.getWidth(), -tex.getHeight());

		//batch.render();
		batch.end();
		//v3.set(0, 0, 0);
		//mat.getTranslation(v3);

		//Gdx.app.log(TAG, "draw " + x + "," + y);

	}

	public void markVisible(Map map, int x, int y) {
		Chunk chunk = find(map, chunkIndex(map, x, y, 0));
		if (chunk == null || chunk.lastSeen == frame) return;
		chunk.lastSeen = frame;
		chunks.removeValue(chunk, true);
		chunks.add(chunk);
	}

	public boolean rebuild(Map map, int x, int y, SpriteBatchN batch) {
		int index = chunkIndex(map, x, y, 0);
		if (index < 0) return false;
		Chunk chunk = find(map, index);
		if (chunk == null) {
			if (chunks.size * CHUNK_BYTES >= budget && chunks.first().lastSeen != frame) {
				chunk = chunks.removeIndex(0);
			} else {
				chunk = new Chunk();
				chunk.buffer.getColorBufferTexture().setFilter(Texture.TextureFilter.Nearest, Texture.TextureFilter.Nearest);
			}
			chunk.map = map;
			chunk.index = index;
			chunk.lastSeen = frame;
			chunks.add(chunk);
		} else if (!map.dirty[index] && chunk.renderedTexture == chunk.buffer.getColorBufferTexture()) {
			return false;
		}
		cacheChunk(map, index, map.tiles, map.backTiles, batch, chunk.buffer);
		chunk.renderedTexture = chunk.buffer.getColorBufferTexture();
		map.dirty[index] = false;
		return true;
	}

	/**
	 * The vertex colour of a tile: its light layer in {@code r}, as {@code (layer + .5) / 128}. Sky-lit tiles add
	 * {@code 8 * sky} (sky is 0..15) to the layer; the shader splits the two again. The offset is .75 there so the
	 * shader's truncation of the 8-bit result lands on the right integer for every value up to 127.
	 */
	private Color layerColor(int layer, int sky) {
		if (sky == 0) return SpriteAnimationSystem.LAYER_COLORS[layer];
		return skyTint.set((layer + 8 * sky + .75f) / 128f, 0f, 0f, 1f);
	}
	private final Color skyTint = new Color();

	public void add(Sprite s, SpriteBatchN batch) {
		add(s, batch, 0);
	}
	public void add(Sprite s, SpriteBatchN batch, int sky) {
		s.setColor(layerColor(Light.MAP_FRONT_LAYER, sky));
		s.draw(batch);
	}
	public void addB(Sprite s, SpriteBatchN batch) {
		addB(s, batch, 0);
	}
	public void addB(Sprite s, SpriteBatchN batch, int sky) {
		s.setColor(layerColor(Light.MAP_BACK_LAYER, sky));
		s.draw(batch);
	}
	public void addFG(Sprite s, SpriteBatchN batch) {
		addFG(s, batch, 0);
	}
	public void addFG(Sprite s, SpriteBatchN batch, int sky) {
		s.setColor(layerColor(Light.MAP_FOREGROUND_LAYER, sky));
		s.draw(batch);
	}
	public void addLit(Sprite s, SpriteBatchN batch){
		addLit(s, batch, 0);
	}
	public void addLit(Sprite s, SpriteBatchN batch, int sky){
		s.setColor(layerColor(Light.MAP_LIT_LAYER, sky));
		s.draw(batch);
	}

	private void cacheChunk(Map map, int index, int[] tiles, int[] backTiles, SpriteBatchN batch, FrameBuffer buffer) {

		Sprite s = null;
		int w = MapRenderSystem.RENDER_SIZE * Main.PPM;
		int h = MapRenderSystem.RENDER_SIZE * Main.PPM;
		buffer.begin();
		Gdx.gl.glClear(GL20.GL_COLOR_BUFFER_BIT);
		//batch.setShader(cacheShader);
		//batch.enableBlending();
		//batch.setShader(cacheShader);
		//batch.setColor(Color.BLACK);
		batch.setColor(Color.WHITE);
		batch.getProjectionMatrix().setToOrtho2D(0, 0, w, h);
		batch.begin();

		int x = index / (map.width / MapRenderSystem.RENDER_SIZE);
		int y = index % (map.height / MapRenderSystem.RENDER_SIZE);
		x *= MapRenderSystem.RENDER_SIZE;
		y *= MapRenderSystem.RENDER_SIZE;
		for (int tx = 0; tx < MapRenderSystem.RENDER_SIZE; tx++){
			for (int ty = 0; ty < MapRenderSystem.RENDER_SIZE; ty++){
				int id = tiles[ty+y+(tx+x)*map.width];
				//if (id != 0)Gdx.app.log(TAG,  "update  "+tx+","+ty + "  "+((id & Map.ID_MASK)>>Map.ID_BITS));
				int sky = 0;
				if (map.skyLit && map.mapSystem != null && (id != 0 || backTiles[ty+y+(tx+x)*map.width] != 0)) {
					sky = map.mapSystem.skyLevel(map, (int) map.offset.x + x + tx, (int) map.offset.y + y + ty);
				}
				if ((id & Map.ID_MASK) != 0){
					int tile = id & Map.TILE_MASK;
					BlockDefinition def = MapSystem.defs[(id&Map.ID_MASK) >> Map.ID_BITS];
					//Gdx.app.log(TAG,  "update  "+((id&Map.ID_MASK) >> Map.ID_BITS));
					s = findSprite(tile);

					if (s == null) throw new GdxRuntimeException("Sprite not found: "+tile);
					//s.setPosition(Main.PPM*tx ,  Main.PPM*ty);
					s.setPosition( Main.PPM*(tx-.5f) ,  Main.PPM*(ty-.5f));
					if (def.isSeeThrough) {
						int bid = backTiles[ty+y+(tx+x)*map.width];
						int tileb = bid & Map.TILE_MASK;
						if (bid != 0){
							Sprite s2 = findSprite(tileb);
							if (s2 == null) throw new GdxRuntimeException("Sprite not found: "+tileb);
							s2.setPosition( Main.PPM*(tx-.5f) ,  Main.PPM*(ty-.5f));
							addB(s2, batch, sky);
						}
						addFG(s, batch, sky);
						//Gdx.app.log(TAG, "addingB "+s.getX());
					}
					else if (def.isLit)addLit(s, batch, sky);
					else add(s, batch, sky);
				} else {
					int bid = backTiles[ty+y+(tx+x)*map.width];
					int tile = bid & Map.TILE_MASK;
					if (bid != 0){
						s = findSprite(tile);
						if (s == null) throw new GdxRuntimeException("Sprite not found: "+tile);
						s.setPosition( Main.PPM*(tx-.5f) ,  Main.PPM*(ty-.5f));
						//Gdx.app.log(TAG, "addingB "+tile + "  " + tx);
						addB(s, batch, sky);

					}
				}
			}
		}
		batch.end();
		buffer.end();
		batch.setColor(Color.WHITE);
		//Gdx.app.log(TAG,  "done cache chunk  "+index);
	}

	public static Sprite findSprite(int i) {
		//Gdx.app.log(TAG,  "find "+i);
		if (sprites[i] != null) return sprites[i];
		//Gdx.app.log(TAG,  "create"+i);
		Sprite s = atlas.createSprite(SPRITE_FILENAME_PREFIX, i);
		if (s == null) throw new GdxRuntimeException("null spr " + i + Data.getString(i));
		s.setSize(Main.PPM*2, Main.PPM*2);
		sprites[i] = s;
		s.setTexture(atlasTexture);
		//s.setColor(Color.BLACK);
		//Gdx.app.log(TAG,  "done create  "+i + " " + s.getU() + " v "+s.getV() + " u2:"+s.getU2() + ", " + s.getV2() );
		return s;

	}

	public void endFrame() {
		// Keep the visible working set even when an unusually large viewport exceeds the budget.
		while (chunks.size * CHUNK_BYTES > budget && chunks.first().lastSeen != frame) {
			chunks.removeIndex(0).buffer.dispose();
		}
	}

	public void remove(Map map) {
		for (int i = chunks.size - 1; i >= 0; i--) {
			if (chunks.get(i).map == map) chunks.removeIndex(i).buffer.dispose();
		}
	}

	public static void setAtlas(TextureAtlas tileAtlas, Texture texture) {
		Arrays.fill(sprites, null);
		atlas = tileAtlas;
		atlasTexture = texture;
	}

	public void dispose() {
		while (chunks.size > 0) chunks.pop().buffer.dispose();
		cacheShader.dispose();
	}
}
