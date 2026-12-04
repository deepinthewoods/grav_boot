package com.niz.game;

/** Pause state scoped to one simulation. */
public final class GameLoopState {
    public boolean paused;
    public boolean unPause;
    /**
     * True while the world is waiting for chunks the players are about to need ({@code OverworldSystem} sets it): the
     * fixed simulation ticks hold, rendering, the UI and the world jobs keep running. See {@link FixedStep}.
     */
    public boolean worldStalled;
}
