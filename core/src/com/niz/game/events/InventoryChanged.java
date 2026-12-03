package com.niz.game.events;

public final class InventoryChanged {
    public final long playerId;
    public final long revision;

    public InventoryChanged(long playerId, long revision) {
        this.playerId = playerId;
        this.revision = revision;
    }
}
