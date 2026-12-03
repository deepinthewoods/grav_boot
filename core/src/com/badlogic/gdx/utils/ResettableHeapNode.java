package com.badlogic.gdx.utils;

/** Provides pooled subclasses access to the package-private fields of a detached libGDX heap node. */
public abstract class ResettableHeapNode extends BinaryHeap.Node {
    protected ResettableHeapNode(float value) {
        super(value);
    }

    protected final void resetHeapNode(float initialValue) {
        value = initialValue;
        index = 0;
    }
}
