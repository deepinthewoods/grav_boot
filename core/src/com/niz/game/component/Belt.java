package com.niz.game.component;

import java.util.Arrays;
import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.utils.Pool.Poolable;

public class Belt implements Component, Poolable {
    public static final int SLOTS = 8;
    public int[] hashes = new int[SLOTS];
    public int[] doings = new int[SLOTS];
    public int activeSlot;
    public transient long revision;

    public void clear(int slot) {
        hashes[slot] = 0;
        doings[slot] = 0;
    }

    @Override
    public void reset() {
        Arrays.fill(hashes, 0);
        Arrays.fill(doings, 0);
        activeSlot = 0;
        revision = 0;
    }
}
