package com.niz.game.commands;

import com.niz.game.GameEngine;
import com.badlogic.ashley.core.EntitySystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class CommandQueueTest {
    @Test
    void queuedCommandsRunInOrderBeforeSimulationAndOnlyOnTheNextTick() {
        GameEngine engine = new GameEngine();
        CommandQueue queue = engine.commandQueue;
        StringBuilder order = new StringBuilder();
        engine.addSystem(new CommandSystem(queue));
        engine.addSystem(new EntitySystem() {
            @Override
            public void update(float dt) {
                order.append('S');
            }
        });

        queue.enqueue(() -> {
            order.append('A');
            queue.enqueue(() -> order.append('C'));
        });
        queue.enqueue(() -> order.append('B'));
        engine.render(0);
        assertEquals("", order.toString());
        engine.update(1f / 256);
        assertEquals("ABS", order.toString());
        engine.update(1f / 256);
        assertEquals("ABSCS", order.toString());
    }
}
