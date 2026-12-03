package com.niz.game.events;

import com.badlogic.ashley.signals.Signal;

/** Engine-owned home for one final Ashley Signal per migrated event. */
public final class GameEvents {
    public final Signal<DoorsAvailable> doorsAvailable = new Signal<>();
}
