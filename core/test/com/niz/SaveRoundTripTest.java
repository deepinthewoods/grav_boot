package com.niz;

import com.niz.game.GameEngine;
import com.niz.world.WorldDefinition;

import com.niz.game.item.ItemDefinitions;

import java.io.File;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.Gdx;
import com.badlogic.ashley.signals.Listener;
import com.niz.game.commands.CommandSystem;
import com.niz.game.events.InventoryChanged;
import com.niz.game.component.Belt;
import com.niz.game.item.ItemModifier;
import com.niz.game.system.InventorySystem;
import com.badlogic.gdx.utils.Array;
import com.niz.game.action.core.Action;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.impl.ADoNothing;
import com.niz.game.component.Inventory;
import com.niz.game.component.Player;
import com.niz.game.component.Position;
import com.niz.game.item.Item;
import com.niz.world.persistence.EntitySerializationSystem;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SaveRoundTripTest extends HeadlessTest {
    @TempDir File directory;
    private final GameEngine engine = new GameEngine();
    private final WorldDefinition world = new WorldDefinition();
    private final EntitySerializationSystem saves = new EntitySerializationSystem();
    private PooledEntity player;
    private Item item;

    @BeforeEach
    void createWorld() {
        engine.addSystem(saves);
        world.folder = Gdx.files.absolute(directory.getAbsolutePath());
        player = engine.createEntity();
        player.add(Belt.class);
        player.add(Player.class).index = 3;
        player.add(Position.class).pos.set(-3.5f, 14.25f);
        item = new Item();
        item.set(16, 7, .625f);
        item.hash = 73;
        player.add(Inventory.class).addItem(item);
        ADoNothing action = new ADoNothing();
        action.lanes = Action.LANE_PATH;
        player.add(ActionList.class).addToEnd(action);
        engine.addEntity(player);
    }

    @Test
    void playerEntityRoundTripsThroughPlayerFile() {
        item.modifiers.add(ItemModifier.REINFORCED);
        saves.saveAllNow(world.folder);
        PooledEntity loaded = load();

        assertNotSame(player, loaded);
        assertEquals(player.getId(), loaded.getId());
        assertEquals(3, loaded.getComponent(Player.class).index);
        assertEquals(player.getComponent(Position.class).pos, loaded.getComponent(Position.class).pos);
        Inventory inventory = loaded.getComponent(Inventory.class);
        assertEquals(1, inventory.items.size);
        Item restored = inventory.getItem(item.hash);
        assertNotNull(restored);
        assertNotSame(item, restored);
        assertEquals(item.hash, restored.hash);
        assertEquals(item.id, restored.id);
        assertEquals(item.count, restored.count);
        assertEquals(item.durability, restored.durability);
        assertEquals(item.modifiers, restored.modifiers);
        ActionList actions = loaded.getComponent(ActionList.class);
        assertEquals(1, actions.size());
        ADoNothing action = actions.getAction(ADoNothing.class);
        assertNotNull(action);
        assertEquals(Action.LANE_PATH, action.lanes);
        assertSame(actions, action.parent);
    }

    @Test
    void beltAndEquippedDoingRoundTripAfterQueuedCommands() {
        ItemDefinitions.initItemDefs();
        engine.addSystem(new CommandSystem(engine.commandQueue));
        engine.addSystem(new InventorySystem());
        Belt belt = player.getComponent(Belt.class);
        Inventory inv = player.getComponent(Inventory.class);
        engine.update(0);
        java.util.List<Integer> committed = new java.util.ArrayList<>();
        Listener<InventoryChanged> listener = (signal, change) -> {
            assertEquals(player.getId(), change.playerId);
            assertEquals(belt.revision, change.revision);
            committed.add(belt.activeSlot);
        };
        engine.events.inventoryChanged.add(listener);
        try {
            engine.commands.equip(player.getId(), item.hash, 1);
            engine.commands.equip(player.getId(), item.hash, 4);
            engine.commands.selectBeltSlot(player.getId(), 2);
            engine.commands.selectDoing(player.getId(), 4, item.hash, 2);
            assertEquals(0, belt.hashes[4]);
            engine.update(0);
            assertEquals(java.util.Arrays.asList(1, 4, 2, 4), committed);
            assertEquals(0, belt.hashes[1]);
            assertSame(item, inv.getActiveItem(inv.activeLimb));
            saves.saveAllNow(world.folder);
            PooledEntity loaded = load();
            Belt restored = loaded.getComponent(Belt.class);
            assertArrayEquals(belt.hashes, restored.hashes);
            assertArrayEquals(belt.doings, restored.doings);
            assertEquals(4, restored.activeSlot);
            assertEquals(2, restored.doings[4]);
            Inventory loadedInv = loaded.getComponent(Inventory.class);
            assertEquals(inv.activeLimb, loadedInv.activeLimb);
            assertSame(inv.getActiveDoing(inv.activeLimb), loadedInv.getActiveDoing(loadedInv.activeLimb));
        } finally {
            engine.events.inventoryChanged.remove(listener);
        }
    }

    private PooledEntity load() {
        Array<PooledEntity> players = new Array<>();
        saves.loadGame(world.folder, players);
        assertEquals(1, players.size);
        return players.first();
    }
}
