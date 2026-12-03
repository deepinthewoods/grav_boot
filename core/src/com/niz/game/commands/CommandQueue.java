package com.niz.game.commands;

import com.niz.game.system.RoomSystem;
import com.niz.game.system.RaceSystem;
import com.niz.game.system.DragControllerSystem;
import com.badlogic.ashley.core.EngineNiz;
import com.niz.game.system.DoorSystem;
import com.niz.game.system.InventorySystem;

import java.util.ArrayDeque;
import com.badlogic.ashley.core.Entity;
import com.niz.game.entity.EntityFactory;

/** Game-thread FIFO. Typed command methods enqueue their work here. */
public final class CommandQueue implements GameCommands {
    private final ArrayDeque<Runnable> pending = new ArrayDeque<>();

    private final EngineNiz engine;

    public CommandQueue(EngineNiz engine) {
        this.engine = engine;
    }

    @Override
    public void requestPath(long playerId, int x, int y) {
        enqueue(() -> {
            Entity player = engine.getEntity(playerId);
            if (player != null) EntityFactory.requestPath(engine, player, x, y);
        });
    }

    @Override
    public void useDoor(long playerId, long doorId) {
        enqueue(() -> {
            DoorSystem doors = engine.getSystem(DoorSystem.class);
            if (doors != null) doors.useDoor(playerId, doorId);
        });
    }

    @Override
    public void equip(long playerId, int itemHash, int slot) {
        enqueue(() -> engine.getSystem(InventorySystem.class).equip(playerId, itemHash, slot));
    }

    @Override
    public void selectBeltSlot(long playerId, int slot) {
        enqueue(() -> engine.getSystem(InventorySystem.class).selectBeltSlot(playerId, slot));
    }

    @Override
    public void selectDoing(long playerId, int slot, int itemHash, int doing) {
        enqueue(() -> engine.getSystem(InventorySystem.class).selectDoing(playerId, slot, itemHash, doing));
    }

    @Override
    public void selectCharacter(long id) {
        enqueue(() -> engine.getSystem(DragControllerSystem.class).selectCharacter(id));
    }

    @Override
    public void populatePaperdoll(long playerId, int[] races) {
        int[] selection = races.clone();
        enqueue(() -> engine.getSystem(RaceSystem.class).populatePaperdoll(playerId, selection));
    }

    @Override
    public void editRoomCorner(boolean patch, boolean maximum) {
        enqueue(() -> engine.getSystem(RoomSystem.class).editCorner(patch, maximum));
    }

    @Override
    public void finishRoomEdit() {
        enqueue(() -> engine.getSystem(RoomSystem.class).finishEdit());
    }

    @Override
    public void saveRoom() {
        enqueue(() -> engine.getSystem(RoomSystem.class).saveRoom());
    }

    void enqueue(Runnable command) {
        pending.addLast(command);
    }

    void drain() {
        // Commands submitted during a drain belong to the following tick.
        for (int remaining = pending.size(); remaining > 0; remaining--) {
            pending.removeFirst().run();
        }
    }
}
