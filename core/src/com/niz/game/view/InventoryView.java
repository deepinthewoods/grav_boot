package com.niz.game.view;

import com.niz.game.item.ItemDefinitions;

import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.utils.IntMap;
import com.niz.game.component.Belt;
import com.niz.game.component.Inventory;
import com.niz.game.component.Race;
import com.niz.game.item.Item;
import com.niz.game.item.ItemDef;

/** A snapshot. Widgets can hold it across ticks, including after an item returns to its pool. */
public final class InventoryView {
    public static final int SLOTS = Belt.SLOTS;
    public final long playerId;
    public final int activeSlot;
    private final IntMap<Entry> items = new IntMap<>();
    private final int[] hashes, doings;
    private final boolean[] enabled;

    public static final class Entry {
        public final int hash, id, count;
        Entry(Item item) {
            hash = item.hash;
            id = item.id;
            count = item.count;
        }
        public ItemDef definition() { return ItemDefinitions.defs.get(id); }
    }

    public InventoryView(Entity e) {
        playerId = e.getId();
        Belt belt = e.getComponent(Belt.class);
        hashes = belt == null ? new int[SLOTS] : belt.hashes.clone();
        doings = belt == null ? new int[SLOTS] : belt.doings.clone();
        activeSlot = belt == null ? 0 : belt.activeSlot;
        Race race = e.getComponent(Race.class);
        enabled = race == null ? new boolean[Race.TOTAL_BODY_PARTS] : race.enabledLimb.clone();
        for (Item item : e.getComponent(Inventory.class).items.values()) items.put(item.hash, new Entry(item));
    }

    public Iterable<Entry> items() { return items.values().toArray(); }
    public Entry slot(int slot) { return items.get(hashes[slot]); }
    public int doing(int slot) { return doings[slot]; }
    public boolean enabled(int limb) { return enabled[limb]; }
    public ItemDef definition(int slot) {
        Entry entry = slot(slot);
        return entry == null ? ItemDefinitions.defaultItem.getDef() : entry.definition();
    }
}
