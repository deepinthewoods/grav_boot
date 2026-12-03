package com.niz.game.commands;

import com.badlogic.ashley.core.EntitySystem;

public final class CommandSystem extends EntitySystem {
    private final CommandQueue queue;

    public CommandSystem(CommandQueue queue) {
        this.queue = queue;
    }

    @Override
    public void update(float deltaTime) {
        queue.drain();
    }
}
