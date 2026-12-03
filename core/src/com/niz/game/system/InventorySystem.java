package com.niz.game.system;

import com.niz.game.GameEngine;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.component.Belt;
import com.niz.game.component.Inventory;
import com.niz.game.component.Player;
import com.niz.game.component.Race;
import com.niz.game.events.InventoryChanged;
import com.niz.game.item.Item;

public class InventorySystem extends EntitySystem {
    private GameEngine engine;
    private ImmutableArray<Entity> entities;

    @Override
    public void addedToEngine(Engine engine) {
        this.engine = (GameEngine) engine;
        entities = engine.getEntitiesFor(Family.all(Inventory.class).get());
    }

    @Override
    public void update(float dt) {
        for (Entity e : entities) {
            Inventory inv = e.getComponent(Inventory.class);
            if (!inv.dirty) continue;
            inv.update();
            inv.dirty = false;
            Belt belt = e.getComponent(Belt.class);
            if (belt == null || e.getComponent(Player.class) == null) continue;
            for (int i = 0; i < Belt.SLOTS; i++) {
                if (belt.hashes[i] != 0 && inv.getItem(belt.hashes[i]) == null) {
                    belt.clear(i);
                    inv.dirtyLimbs = true;
                }
            }
            changed(e, belt);
        }
    }

    private void changed(Entity e, Belt belt) {
        engine.events.inventoryChanged.dispatch(new InventoryChanged(e.getId(), ++belt.revision));
    }

    private Entity player(long id, int slot) {
        Entity e = engine.getEntity(id);
        if (slot < 0 || slot >= Belt.SLOTS || e == null || e.getComponent(Player.class) == null
                || e.getComponent(Belt.class) == null || e.getComponent(Inventory.class) == null) return null;
        return e;
    }

    public void equip(long playerId, int itemHash, int slot) {
        Entity e = player(playerId, slot);
        if (e == null || e.getComponent(Inventory.class).getItem(itemHash) == null) return;
        Belt belt = e.getComponent(Belt.class);
        for (int i = 0; i < Belt.SLOTS; i++) {
            if (belt.hashes[i] == itemHash) belt.clear(i);
        }
        belt.hashes[slot] = itemHash;
        belt.doings[slot] = 0;
        activate(e, belt, slot);
        changed(e, belt);
    }

    public void selectBeltSlot(long id, int slot) {
        Entity e = player(id, slot);
        if (e == null) return;
        Belt belt = e.getComponent(Belt.class);
        activate(e, belt, slot);
        changed(e, belt);
    }

    public void selectDoing(long id, int slot, int itemHash, int doing) {
        Entity e = player(id, slot);
        if (e == null) return;
        Belt belt = e.getComponent(Belt.class);
        Item item = e.getComponent(Inventory.class).getItem(itemHash);
        if (belt.hashes[slot] != itemHash || item == null || doing < 0 || doing >= item.getDef().doings.size) return;
        Race race = e.getComponent(Race.class);
        if (race != null && !race.enabledLimb[item.getDef().doings.get(doing).limbIndex]) return;
        belt.doings[slot] = doing;
        activate(e, belt, slot);
        changed(e, belt);
    }

    private void activate(Entity e, Belt belt, int slot) {
        Inventory inv = e.getComponent(Inventory.class);
        belt.activeSlot = slot;
        inv.setActiveItem(belt.hashes[slot], belt.doings[slot]);
        inv.dirtyLimbs = true;
    }

    public void equipStartItems(Entity e) {
        Belt belt = e.getComponent(Belt.class);
        int slot = 0;
        for (Item item : e.getComponent(Inventory.class).items.values()) {
            if (slot == Belt.SLOTS - 1) break;
            belt.hashes[slot] = item.hash;
            activate(e, belt, slot++);
        }
        changed(e, belt);
    }
}
