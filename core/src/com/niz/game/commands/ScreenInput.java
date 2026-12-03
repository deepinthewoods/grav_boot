package com.niz.game.commands;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.IntArray;
import com.niz.game.component.Control;
import com.niz.game.system.DragBlockSystem;
import com.niz.game.system.DragControllerSystem;
import com.niz.game.system.PlayerInputSystem;

/** Game-thread mailbox for the first player's touch controls. */
public final class ScreenInput {
    private final EngineNiz engine;
    private final IntArray buttons = new IntArray();
    private final boolean[] changed = new boolean[com.niz.game.Input.NUMBER_OF_BUTTONS];
    private long appliedTick = -1;
    private float aimX, aimY;
    private boolean hasAim;

    public ScreenInput(EngineNiz engine) {
        this.engine = engine;
    }

    public void button(int code, boolean pressed) {
        buttons.add(pressed ? code : ~code);
        DragControllerSystem selection = engine.getSystem(DragControllerSystem.class);
        if (pressed && selection != null) selection.press();
    }

    public void aim(float x, float y, float dx) {
        aimX = x;
        aimY = y;
        hasAim = true;
        DragControllerSystem selection = engine.getSystem(DragControllerSystem.class);
        if (selection != null) selection.pan(dx);
    }

    public boolean hasPendingInput() { return hasAim || buttons.size > 0; }

    public void apply(Control control) {
        if (control != null) {
            if (appliedTick != engine.tick) {
                java.util.Arrays.fill(changed, false);
                appliedTick = engine.tick;
            }
            int consumed = 0;
            while (consumed < buttons.size) {
                int edge = buttons.get(consumed);
                int code = edge >= 0 ? edge : ~edge;
                boolean pressed = edge >= 0;
                if (control.pressed[code] != pressed) {
                    if (changed[code]) break;
                    control.pressed[code] = pressed;
                    changed[code] = true;
                }
                consumed++;
            }
            if (consumed > 0) buttons.removeRange(0, consumed - 1);
            if (hasAim) control.rotation.set(aimX - Gdx.graphics.getWidth()/2,
                    aimY - Gdx.graphics.getHeight()/2).nor();
        } else {
            buttons.clear();
        }
        hasAim = false;
    }

    public void cancelTouch() {
        DragControllerSystem selection = engine.getSystem(DragControllerSystem.class);
        if (selection != null) selection.release();
    }

    public void pinch(float x1, float y1, float x2, float y2, float distance) {
        PlayerInputSystem input = engine.getSystem(PlayerInputSystem.class);
        if (input != null) input.pinch(x1, y1, x2, y2, distance);
    }

    public void drag(float dx, float dy) {
        DragBlockSystem blocks = engine.getSystem(DragBlockSystem.class);
        if (blocks != null) blocks.drag(dx, dy);
    }
}
