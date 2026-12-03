package com.niz.app;

import com.niz.game.GameEngine;
import com.niz.ui.Styles;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.SpriteBatchN;
import com.badlogic.gdx.graphics.g2d.TextureAtlas;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.niz.render.anim.Animations;
import com.niz.render.SpriteCacheNiz;
import com.badlogic.gdx.utils.GdxRuntimeException;

import com.badlogic.gdx.graphics.glutils.ShaderProgram;

final class Assets {
	final SpriteBatchN batch = new SpriteBatchN(50);
	final Texture logo = new Texture(Gdx.files.internal("logo.png"));
	TextureAtlas uiAtlas, playerAtlas, atlas;
	Texture tileTexture, blankNormalTexture;
	Skin skin;
	BitmapFont font;
	SpriteBatchN mapBatch, rightBatch;
	ShapeRenderer shapeR;
	ShaderProgram shader;

	void loadGraphics(GameEngine engine) {
		tileTexture = new Texture(Gdx.files.internal("tilesprocessed.png"));
		SpriteCacheNiz.setAtlas(atlas, tileTexture);
		Animations.init(playerAtlas, engine, uiAtlas, atlas);
		blankNormalTexture = new Texture(Gdx.files.internal("blanknormaltexture.png"));
		skin = new Skin();
		font = new BitmapFont(Gdx.files.internal("font/Pixel-12.fnt"), Gdx.files.internal("font/pixelfonts.png"), false);
		font.setUseIntegerPositions(false);
		mapBatch = new SpriteBatchN(1000);
		rightBatch = new SpriteBatchN(5460);
		Styles.makeSkin(skin, uiAtlas);
		shapeR = new ShapeRenderer();
		shader = loadShader();
	}

	private static ShaderProgram loadShader() {
		String vert = Gdx.files.internal("lighting.vert").readString();
		String frag = Gdx.files.internal("lightingtoon.frag").readString();
		ShaderProgram shader = new ShaderProgram(vert, frag);
		if (!shader.isCompiled()) {
			String log = shader.getLog();
			shader.dispose();
			throw new GdxRuntimeException("Could not compile shader: " + log);
		}
		return shader;
	}

	void dispose() {
		if (shader != null) shader.dispose();
		Animations.dispose();
		if (skin != null) skin.dispose();
		if (font != null) font.dispose();
		if (shapeR != null) shapeR.dispose();
		if (mapBatch != null) mapBatch.dispose();
		if (rightBatch != null) rightBatch.dispose();
		batch.dispose();
		logo.dispose();
		if (blankNormalTexture != null) blankNormalTexture.dispose();
		if (tileTexture != null) {
			SpriteCacheNiz.setAtlas(null, null);
			tileTexture.dispose();
		}
		if (atlas != null) atlas.dispose();
		if (uiAtlas != null) uiAtlas.dispose();
		if (playerAtlas != null) playerAtlas.dispose();
	}
}
