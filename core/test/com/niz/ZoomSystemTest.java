package com.niz;

import com.niz.game.GameEngine;

import com.badlogic.ashley.core.Entity;
import com.niz.game.component.Control;
import com.niz.game.component.VectorInput4;
import com.niz.render.ViewState;
import com.niz.game.system.PlayerInputSystem;
import com.niz.game.system.ZoomSystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ZoomSystemTest extends HeadlessTest {
    @Test
    void pinchChangesTargetImmediatelyAndViewOnTheNextZoomUpdate() {
        ViewState view = new ViewState();
        view.width = 1201;
        GameEngine engine = new GameEngine();
        ZoomSystem zoom = new ZoomSystem(view);
        engine.addSystem(zoom);
        PlayerInputSystem input = new PlayerInputSystem();
        engine.addSystem(input);
        Entity player = new Entity().add(new Control()).add(new com.niz.game.component.Player());
        engine.addEntity(player);
        VectorInput4 pinch = new VectorInput4();
        pinch.v2.set(100, 0);
        pinch.v4.set(100, 0);
        zoom.update(0);
        engine.screenInput.pinch(pinch.v.x, pinch.v.y, pinch.v2.x, pinch.v2.y, pinch.v3.dst(pinch.v4));
        pinch.v4.set(50, 0);
        engine.screenInput.pinch(pinch.v.x, pinch.v.y, pinch.v2.x, pinch.v2.y, pinch.v3.dst(pinch.v4));
        assertEquals(1f, view.zoom);
        zoom.update(0);
        assertEquals(12f / 11, view.zoom);
        zoom.scaleBy(Float.NaN);
        view.width = 2400;
        zoom.update(0);
        assertEquals(256f / 150 * 1.2f, view.zoomOutMax);
        zoom.scaleBy(100f);
        for (int i = 0; i < 180; i++) zoom.update(0);
        assertEquals(view.zoomOutMax, view.zoom, .00001f);
        engine.removeSystem(input);
    }
}
