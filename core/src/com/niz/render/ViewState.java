package com.niz.render;

/** Presentation state shared by the render side of one game instance. */
public final class ViewState {
    public int width, height;
    public float zoom = 1f;
    public float zoomOutMax;
    public float onePixel;
}
