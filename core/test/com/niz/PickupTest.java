package com.niz;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.utils.Pool;
import com.badlogic.gdx.utils.Pools;
import com.niz.component.Body;
import com.niz.component.Buckets;
import com.niz.component.Inventory;
import com.niz.component.PickUp;
import com.niz.component.Position;
import com.niz.item.Item;
import com.niz.system.BucketSystem;
import com.niz.system.PickUpCollisionsSystem;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PickupTest {
    private final EngineNiz engine = new EngineNiz(null);

    @Test
    void repeatedPickupsLeaveOnlyTheCollectorAndReturnStackedItemsOnce() {
        engine.addSystem(new BucketSystem());
        engine.addSystem(new PickUpCollisionsSystem());
        PooledEntity collector = bodyInBucket();
        Inventory inventory = collector.add(Inventory.class);
        engine.addEntity(collector);
        Pool<Item> inventoryPool = Pools.get(Item.class);
        Item held = null;

        for (int i = 0; i < 3; i++) {
            PooledEntity pickup = bodyInBucket();
            pickup.add(PickUp.class);
            Item incoming = pickup.add(Item.class);
            incoming.set(16, 2, .75f);
            incoming.hash = 101 + i;
            engine.addEntity(pickup);
            long pickupId = pickup.getId();
            int freeBefore = inventoryPool.getFree();
            assertEquals(2, engine.getEntities().size());

            engine.update(1f / 256);
            engine.update(1f / 256);
            assertFalse(engine.getEntities().contains(pickup, true));
            assertNull(engine.getEntity(pickupId));
            assertEquals(1, engine.getEntities().size());
            assertSame(collector, engine.getEntities().first());
            assertEquals(1, inventory.items.size);
            if (i == 0) held = incoming;
            assertSame(held, inventory.getItem(101));
            assertEquals(2 * (i + 1), held.count);
            assertEquals(16, held.id);

            // Both pools can accept Item. Only the inventory pool owns a consumed stack.
            Item engineItem = engine.createComponent(Item.class);
            assertNotSame(incoming, engineItem);
            assertNotSame(held, engineItem);
            if (i == 0) {
                assertEquals(freeBefore, inventoryPool.getFree());
            } else {
                assertEquals(freeBefore + 1, inventoryPool.getFree());
                assertSame(incoming, inventoryPool.obtain());
            }
        }
    }

    private PooledEntity bodyInBucket() {
        PooledEntity entity = engine.createEntity();
        entity.add(Position.class).pos.set(5, 5);
        Body body = entity.add(Body.class);
        body.width = body.height = .5f;
        entity.add(Buckets.class);
        return entity;
    }
}
