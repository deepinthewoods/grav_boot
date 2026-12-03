package com.niz;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.niz.action.ActionList;
import com.niz.actions.APlayer;
import com.niz.component.*;
import com.niz.observer.Observer;
import com.niz.observer.Subject;
import com.niz.observer.SubjectKeys;
import com.niz.system.BucketSystem;
import com.niz.system.DoorSystem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DoorPromptTest {
    private final EngineNiz engine = new EngineNiz(null);

    @Test
    void overlappingDoorIdsNotifyOncePerChangeAndClearWhenLeaving() {
        engine.addSystem(new BucketSystem());
        engine.addSystem(new DoorSystem());
        PooledEntity player = body();
        player.add(Player.class);
        player.add(Buckets.class);
        engine.addEntity(player);
        PooledEntity first = door(), second = door();
        long secondId = second.getId();
        APlayer action = new APlayer();
        ActionList list = new ActionList();
        list.engine = engine;
        list.e = player;
        list.addToEnd(action);
        List<String> changes = new ArrayList<>();
        Observer listener = (e, event, payload) -> {
            if (event == Subject.Event.ON_DOOR)
                changes.add(payload == null ? "left" : ((OnDoor) payload).doors.toString());
        };
        Subject screen = engine.getSubject(SubjectKeys.SCREEN);
        screen.add(listener);
        try {
            action.onStart();
            tick(action);
            tick(action);
            engine.removeEntity(second);
            PooledEntity third = door();
            tick(action);
            player.getComponent(Position.class).pos.x += 10;
            tick(action);
            tick(action);
            assertEquals(Arrays.asList("[" + first.getId() + ", " + secondId + "]",
                    "[" + first.getId() + ", " + third.getId() + "]", "left"), changes);
        } finally {
            action.onEnd();
            screen.remove(listener);
        }
    }

    private void tick(APlayer action) {
        engine.update(1f / 256);
        action.updateRender(0);
        action.updateRender(0);
    }

    private PooledEntity body() {
        PooledEntity entity = engine.createEntity();
        entity.add(Position.class).pos.set(10, 10);
        Body body = entity.add(Body.class);
        body.width = body.height = .5f;
        return entity;
    }

    private PooledEntity door() {
        PooledEntity entity = body();
        entity.add(Door.class);
        engine.addEntity(entity);
        return entity;
    }
}
