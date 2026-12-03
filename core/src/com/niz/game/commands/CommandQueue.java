package com.niz.game.commands;

import java.util.ArrayDeque;

/** Game-thread FIFO. Typed command methods enqueue their work here. */
public final class CommandQueue implements GameCommands {
    private final ArrayDeque<Runnable> pending = new ArrayDeque<>();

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
