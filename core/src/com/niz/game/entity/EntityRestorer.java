package com.niz.game.entity;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.EngineNiz;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;
import com.niz.game.component.SpriteAnimation;
import com.niz.game.item.Item;
import com.niz.render.anim.Animations;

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
        restoreItemAnimation(entity);
        // Reserve the ID while detached, before any intervening spawns can claim it.
        engine.reserveEntityId(id);
        return entity;
    }

    /**
     * An item on the ground (or in flight) is drawn through its {@link SpriteAnimation}, whose layers and guide are runtime
     * state that is not saved: without them it never starts, and the item is invisible after a reload. Rebuild them from
     * the item's id and the saved rotation. Players restore their animations through the race system instead.
     */
    private static void restoreItemAnimation(PooledEntity entity) {
        SpriteAnimation animation = entity.getComponent(SpriteAnimation.class);
        Item item = entity.getComponent(Item.class);
        if (animation == null || item == null || animation.hasStarted) return;
        if (item.id < 0 || item.id >= Animations.itemSpinLayers.length || Animations.itemSpinLayers[item.id] == null) return;
        animation.initFor(Animations.itemSpinLayers[item.id], animation.restRotation);
    }

    public static void publish(EngineNiz engine, PooledEntity entity) {
        engine.addEntityNoID(entity);
    }
}
