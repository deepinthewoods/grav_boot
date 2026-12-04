package com.niz.game.system;

import com.niz.game.FrameSystem;
import com.niz.app.Main;
import com.niz.render.ViewState;

public class ZoomSystem extends FrameSystem {
    private static final float ZOOM_DETENT_MAX = 1.3f;
    /** Smallest camera zoom (zoomed in): 0.5 shows the world at 2x. */
    public static final float ZOOM_MIN = 0.5f;
    /** Zoom limits are measured against a fixed 256-tile reference, independent of chunk sizes. */
    public static final float ZOOM_REFERENCE_TILES = 256f;
    private final ViewState view;
    private float target = 1f;

    public ZoomSystem(ViewState view) {
        this.view = view;
    }

    public void scaleBy(float factor) {
        if (Float.isNaN(factor)) return;
        float max = Math.max(ZOOM_DETENT_MAX, view.zoomOutMax);
        target = Math.max(ZOOM_MIN, Math.min(max, target * factor));
    }

    @Override
    public void update(float deltaTime) {
        view.zoom = (view.zoom * 10 + target) / 11;
        float screenTiles = view.width / Main.PPM;
        float mapTiles = ZOOM_REFERENCE_TILES;
        view.zoomOutMax = mapTiles / screenTiles * 1.2f;
    }
}
