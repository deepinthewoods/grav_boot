package com.niz;

import com.niz.app.Main;
import com.niz.app.Simulation;
import com.niz.game.GameEngine;

import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.niz.game.component.Physics;
import com.niz.game.component.Position;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SimulationTest extends HeadlessTest {
    @Test
    void bootsAndStepsPhysicsWithoutGL() {
        assertNull(Gdx.gl);
        GameEngine engine = Simulation.headless(Gdx.files.local("../android/assets"));
        try {
            Entity falling = engine.createEntity();
            Position position = engine.createComponent(Position.class);
            falling.add(position);
            falling.add(engine.createComponent(Physics.class));
            engine.addEntity(falling);
            for (int i = 0; i < 32; i++) {
                engine.tick++;
                engine.update(Main.timeStep);
            }
            assertTrue(position.pos.y < 0);
            assertEquals(32, engine.tick);
        } finally {
            engine.dispose();
        }
    }
}
