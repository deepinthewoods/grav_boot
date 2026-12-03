package com.niz.game.commands;

import com.badlogic.ashley.core.EngineNiz;
import com.niz.system.DoorSystem;

import java.util.ArrayDeque;

/** Game-thread FIFO. Typed command methods enqueue their work here. */
public final class CommandQueue implements GameCommands {
    private final ArrayDeque<Runnable> pending = new ArrayDeque<>();

    private final EngineNiz engine;

    public CommandQueue(EngineNiz engine) {
        this.engine = engine;
    }

    @Override
    public void useDoor(long playerId, long doorId) {
        enqueue(() -> {
            DoorSystem doors = engine.getSystem(DoorSystem.class);
            if (doors != null) doors.useDoor(playerId, doorId);
        });
    }

    void enqueue(Runnable command) {
        pending.addLast(command);
    }

    void drain() {
        // Commands submitted during a drain belong to the following tick.
        for (int remaining = pending.size(); remaining > 0; remaining--) {
            pending.removeFirst().run();
        }
    }
}
