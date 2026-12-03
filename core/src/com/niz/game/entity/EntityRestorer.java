package com.niz.game.entity;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.EngineNiz;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;

public final class EntityRestorer {
    private EntityRestorer() {}

    // Deserialization and publication happen at different times in WorkerSystem.
    public static PooledEntity read(Input input, Kryo kryo, EngineNiz engine) {
        long id = input.readLong();
        int count = input.readInt();
        PooledEntity entity = engine.createEntity();
        entity.setUUID(id);
        for (int i = 0; i < count; i++) {
            Class<?> type = kryo.readClass(input).getType();
            entity.add((Component) kryo.readObject(input, type));
        }
        // Reserve the ID while detached, before any intervening spawns can claim it.
        engine.reserveEntityId(id);
        return entity;
    }

    public static void publish(EngineNiz engine, PooledEntity entity) {
        engine.addEntityNoID(entity);
    }
}
