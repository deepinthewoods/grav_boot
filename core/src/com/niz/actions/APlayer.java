package com.niz.actions;

import com.niz.action.Action;

/** Retained for compatibility with serialized player action lists. */
public class APlayer extends Action {
    // Kryo reads older action lists using the original field layout.
    private Object subject;

    @Override public void update(float dt) {}
    @Override public void onEnd() { subject = null; }
    @Override public void onStart() { subject = null; }
}
