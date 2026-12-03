package com.niz;

import com.niz.game.GameEngine;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.signals.Listener;
import com.niz.game.component.*;
import com.niz.game.commands.CommandSystem;
import com.niz.game.events.DoorsAvailable;
import com.niz.game.system.BucketSystem;
import com.niz.game.system.DoorSystem;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class DoorPromptTest {
    private final GameEngine engine = new GameEngine();
    private final List<DoorsAvailable> changes = new ArrayList<>();
    private final Listener<DoorsAvailable> listener = (signal, choices) -> changes.add(choices);
    private PooledEntity player;

    @BeforeEach
    void setUp() {
        engine.addSystem(new CommandSystem(engine.commandQueue));
        engine.addSystem(new BucketSystem());
        engine.addSystem(new DoorSystem());
        player = body();
        player.add(Player.class);
        player.add(Physics.class).onGround = true;
        player.add(Buckets.class);
        engine.addEntity(player);
        engine.events.doorsAvailable.add(listener);
    }

    @AfterEach
    void tearDown() {
        engine.events.doorsAvailable.remove(listener);
    }

    @Test
    void overlappingDoorsPublishStableSnapshotsAndClearWhenLeaving() {
        PooledEntity first = door(20), second = door(30);
        long secondId = second.getId();
        tick();
        tick();
        engine.removeEntity(second);
        PooledEntity third = door(40);
        tick();
        player.getComponent(Position.class).pos.x += 10;
        tick();
        tick();
        assertEquals(3, changes.size());
        assertEquals(2, changes.get(0).size());
        assertEquals(first.getId(), changes.get(0).doorId(0));
        assertEquals(secondId, changes.get(0).doorId(1));
        assertEquals(third.getId(), changes.get(1).doorId(1));
        assertEquals(0, changes.get(2).size());
    }

    @Test
    void choiceAppliesAtTickStartAndClearsPromptAfterTravel() {
        PooledEntity first = door(20), second = door(30);
        tick();
        engine.commands.useDoor(player.getId(), second.getId());
        engine.commands.useDoor(player.getId(), first.getId());
        assertEquals(10f, player.getComponent(Position.class).pos.x);
        Listener<DoorsAvailable> check = (signal, choices) -> {
            assertEquals(player.getId(), choices.playerId);
            assertEquals(0, choices.size());
            assertEquals(30.5f, player.getComponent(Position.class).pos.x);
            assertEquals(13f, player.getComponent(Position.class).pos.y);
            assertFalse(player.getComponent(Physics.class).onGround);
            assertNull(player.getComponent(OnDoor.class));
        };
        engine.events.doorsAvailable.add(check);
        try {
            tick();
            assertEquals(2, changes.size());
            assertEquals(30.5f, player.getComponent(Position.class).pos.x);
        } finally {
            engine.events.doorsAvailable.remove(check);
        }
    }

    @Test
    void singleDoorAutomaticallyTravelsOnFollowingTick() {
        door(20);
        tick();
        assertEquals(10f, player.getComponent(Position.class).pos.x);
        tick();
        assertEquals(20.5f, player.getComponent(Position.class).pos.x);
        assertNull(player.getComponent(OnDoor.class));
        assertEquals(0, changes.get(1).size());
    }

    @Test
    void removingPlayerClearsPromptAndInvalidatesPendingChoice() {
        door(20);
        PooledEntity second = door(30);
        tick();
        engine.commands.useDoor(player.getId(), second.getId());
        engine.removeEntity(player);
        tick();
        assertEquals(2, changes.size());
        assertEquals(0, changes.get(1).size());
    }

    private void tick() {
        engine.update(1f / 256);
    }

    private PooledEntity body() {
        PooledEntity entity = engine.createEntity();
        entity.add(Position.class).pos.set(10, 10);
        Body body = entity.add(Body.class);
        body.width = body.height = .5f;
        return entity;
    }

    private PooledEntity door(int x) {
        PooledEntity entity = body();
        entity.add(Door.class).endPoint.set(x, 12);
        engine.addEntity(entity);
        return entity;
    }
}
