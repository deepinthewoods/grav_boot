package com.niz;

import com.niz.game.GameEngine;
import com.niz.world.blocks.BlockDefinition;

import com.badlogic.ashley.core.Entity;
import com.niz.game.component.Body;
import com.niz.world.map.Map;
import com.niz.game.component.OnMap;
import com.niz.game.component.Physics;
import com.niz.game.component.Position;
import com.niz.game.system.MapCollisionSystem;
import com.niz.world.map.MapSystem;
import com.niz.game.component.BitmaskedCollisions;
import com.niz.game.component.CollisionComponent;
import com.niz.game.physics.BitmaskedCollisionFilter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CollisionFilterTest extends HeadlessTest {
    @Test
    void onlyVetoesTheLegacyShiftedLowBit() {
        Entity entity = new Entity();
        BitmaskedCollisionFilter filter = new BitmaskedCollisionFilter();
        assertTrue(filter.shouldCollide(entity, 7, CollisionComponent.TOP));
        BitmaskedCollisions mask = new BitmaskedCollisions();
        entity.add(mask);
        mask.startBit = 0;
        assertFalse(filter.shouldCollide(entity, 7, CollisionComponent.RIGHT));
        assertTrue(filter.shouldCollide(entity, 6, CollisionComponent.BOTTOM));
        mask.startBit = 1;
        assertTrue(filter.shouldCollide(entity, 7, CollisionComponent.LEFT));
    }

    @Test
    void maskedSolidVetoCarriesIntoTheAdjacentSlopeProbe() {
        GameEngine engine = new GameEngine();
        MapCollisionSystem collisions = new MapCollisionSystem(new BitmaskedCollisionFilter());
        engine.addSystem(collisions);
        BlockDefinition[] previousDefs = MapSystem.defs;
        try {
            engine.addSystem(new MapSystem());
            Entity entity = new Entity();
            OnMap onMap = new OnMap();
            onMap.map = new Map(4, 4);
            onMap.map.tiles[1] = (1 << Map.ID_BITS) | 1;
            onMap.map.tiles[5] = (4 << Map.ID_BITS) | (6 << 3); // half-height slope
            Position position = new Position();
            position.pos.set(1f, 1.75f);
            Physics physics = new Physics();
            Body body = new Body();
            body.width = .25f;
            entity.add(onMap).add(position).add(body).add(physics).add(new BitmaskedCollisions());

            collisions.doY(physics, entity);
            assertFalse(physics.onGround);
            assertEquals(1.75f, position.pos.y);

            entity.remove(BitmaskedCollisions.class);
            collisions.doY(physics, entity);
            assertTrue(physics.onGround);
            assertEquals(2f, position.pos.y);
        } finally {
            MapSystem.defs = previousDefs;
        }
    }
}
