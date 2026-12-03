package com.niz;

import com.niz.world.map.Map;

import com.niz.game.Input;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.utils.BinaryHeap;
import com.niz.game.component.*;
import com.niz.game.entity.EntityFactory;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EntityReuseTest extends HeadlessTest {
    @Test void detachedComponentsResetBeforeTheNextOwnerUsesThem() {
        EngineNiz engine = new EngineNiz();
        EngineNiz.PooledEntity first = engine.createEntity();
        Control control = first.add(Control.class);
        control.pressed[Input.JUMP] = true;
        control.rotation.set(7, 4);
        Light light = first.add(Light.class);
        light.range = 0;
        light.falloff[Light.MAP_BACK_LAYER].setZero();
        BinaryHeap<Light> heap = new BinaryHeap<>();
        heap.add(light, 99);
        heap.pop();
        first.add(DragOption.class).disabled = true;
        first.add(LineBody.class).offsetB.set(5, 8);
        engine.addEntity(first);
        engine.removeEntity(first);

        EngineNiz.PooledEntity next = engine.createEntity();
        assertSame(control, next.add(Control.class));
        assertFalse(control.pressed[Input.JUMP]);
        assertTrue(control.rotation.isZero());
        assertSame(light, next.add(Light.class));
        assertEquals(1f, light.getValue());
        assertEquals(8, light.range);
        assertEquals(10f, light.falloff[Light.MAP_BACK_LAYER].z);
        assertFalse(next.add(DragOption.class).disabled);
        assertTrue(next.add(LineBody.class).offsetB.isZero());
    }

    @Test void selectionMapCanReuseAChunkBeforeJumpPathsExist() {
        EngineNiz engine = new EngineNiz();
        int size = com.niz.game.system.MapRenderSystem.RENDER_SIZE;
        Map chunk = engine.createComponent(Map.class).size(size, size);
        chunk.dirtyPath.set(7);
        chunk.setLocal(4, 3, 91);
        engine.freeComponent(chunk);
        Map selection = engine.createComponent(Map.class).size(size, size);
        assertSame(chunk, selection);
        assertEquals(-1, selection.dirtyPath.nextSetBit(0));
        assertEquals(0, selection.get(4, 3));
        assertTrue(selection.dirty[0]);
    }

    @Test void touchPathTargetsTheExistingEntity() {
        EngineNiz engine = new EngineNiz();
        long id = EntityFactory.spawnDragger(engine);
        Entity actor = engine.getEntity(id);
        EntityFactory.requestPath(engine, actor, 3, 7);
        EntityFactory.requestPath(engine, actor, -2, 4);
        assertEquals(1, engine.getEntities().size());
        assertSame(actor, engine.getEntity(id));
        assertEquals(-2, actor.getComponent(Pathfind.class).targetX);
        assertEquals(4, actor.getComponent(Pathfind.class).targetY);
    }

    @Test void landedProjectileTakesPickupBounds() {
        EngineNiz engine = new EngineNiz();
        EngineNiz.PooledEntity entity = engine.createEntity();
        entity.add(LineBody.class);
        Body body = entity.add(Body.class);
        body.width = body.height = .0005f;
        com.niz.game.action.core.ActionList actions = entity.add(com.niz.game.action.core.ActionList.class);
        actions.engine = engine;
        actions.e = entity;
        com.niz.game.action.impl.AItemOnGround landed = new com.niz.game.action.impl.AItemOnGround();
        actions.addToStart(landed);
        landed.onStart();
        assertSame(body, entity.getComponent(Body.class));
        assertEquals(.5f, body.width);
        assertEquals(.5f, body.height);
        assertNotNull(entity.getComponent(PickUp.class));
    }
}
