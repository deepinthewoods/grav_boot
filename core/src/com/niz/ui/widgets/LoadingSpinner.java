package com.niz.ui.widgets;

import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.Texture;
import com.badlogic.gdx.graphics.Texture.TextureFilter;
import com.badlogic.gdx.graphics.glutils.PixmapTextureData;
import com.badlogic.gdx.scenes.scene2d.Group;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Label;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.Drawable;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.utils.Align;
import com.niz.game.GameEngine;
import com.badlogic.gdx.utils.Disposable;
import com.badlogic.ashley.signals.Listener;

/**
 * A turning ring and a "Loading" label in the middle of the screen, shown while the simulation is held for lack of
 * chunks ({@code GameEvents.worldStalled}). It appears only when the stall has lasted {@link #SHOW_AFTER} seconds, so a
 * short wait does not flicker. The ring is drawn into a texture at start-up, so it needs no atlas art and looks the same
 * on every platform.
 */
public final class LoadingSpinner extends Group implements Disposable {
	/** Seconds a stall must last before the spinner shows. */
	public static final float SHOW_AFTER = 0.15f;
	private static final int DOTS = 12, SIZE = 96;
	private static final float TURNS_PER_SECOND = 0.8f;

	private final GameEngine engine;
	private final Pixmap pixmap;
	private final Texture texture;
	private final Image ring;
	private final Label label;
	private boolean stalled;
	private float stalledFor, time;

	private final Listener<Boolean> listener = (signal, stall) -> {
		stalled = stall;
		stalledFor = 0f;
	};

	public LoadingSpinner(GameEngine engine, Skin skin) {
		this.engine = engine;
		pixmap = new Pixmap(SIZE, SIZE, Pixmap.Format.RGBA8888);
		pixmap.setColor(0, 0, 0, 0);
		pixmap.fill();
		float centre = SIZE / 2f, radius = SIZE / 2f - 9f;
		for (int i = 0; i < DOTS; i++) {
			// The dot after the brightest one fades out around the ring: the head of the "tail".
			float angle = (float) (i * 2 * Math.PI / DOTS);
			pixmap.setColor(1f, 1f, 1f, 0.15f + 0.85f * i / (DOTS - 1));
			pixmap.fillCircle(Math.round(centre + radius * (float) Math.cos(angle)),
					Math.round(centre + radius * (float) Math.sin(angle)), 6);
		}
		// Managed: reloaded from the pixmap when the GL context is lost (Android).
		texture = new Texture(new PixmapTextureData(pixmap, null, false, false, true));
		texture.setFilter(TextureFilter.Linear, TextureFilter.Linear);
		Drawable drawable = new TextureRegionDrawable(new TextureRegion(texture));
		ring = new Image(drawable);
		ring.setSize(SIZE, SIZE);
		ring.setOrigin(SIZE / 2f, SIZE / 2f);
		label = new Label("Loading", skin, "iteminfotitle");
		label.setAlignment(Align.center);
		label.setFontScale(0.6f);
		label.setColor(Color.WHITE);
		addActor(ring);
		addActor(label);
		setTouchable(Touchable.disabled);
		setVisible(false);
		engine.events.worldStalled.add(listener);
	}

	/** True when the spinner is on screen. */
	public boolean showing() {
		return isVisible();
	}

	@Override
	public void act(float delta) {
		super.act(delta);
		boolean show = stalled && (stalledFor += delta) >= SHOW_AFTER;
		if (show != isVisible()) {
			setVisible(show);
			if (show) toFront();
		}
		if (!show) return;
		time += delta;
		// Whole steps of one dot, like a classic spinner.
		float step = 360f / DOTS;
		ring.setRotation(-(float) Math.floor(time * TURNS_PER_SECOND * DOTS) * step);
		float width = getStage() == null ? 0f : getStage().getWidth(), height = getStage() == null ? 0f : getStage().getHeight();
		ring.setPosition(width / 2f - SIZE / 2f, height / 2f - SIZE / 2f + 20f);
		label.setWidth(Math.max(label.getPrefWidth(), 120f));
		label.setHeight(label.getPrefHeight());
		label.setPosition(width / 2f - label.getWidth() / 2f, ring.getY() - label.getHeight() - 8f);
	}

	@Override
	public void dispose() {
		engine.events.worldStalled.remove(listener);
		texture.dispose();
		pixmap.dispose();
	}
}
