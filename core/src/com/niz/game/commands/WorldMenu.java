package com.niz.game.commands;

import com.niz.WorldDefinition;

public interface WorldMenu {
    long tick();
    boolean readyToStart();
    void startWorld(WorldDefinition definition);
}
