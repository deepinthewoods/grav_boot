package com.niz.game.events;

public final class BeltToast {
    public final long playerId;
    public final int slot;

    public BeltToast(long playerId, int slot) {
        this.playerId = playerId;
        this.slot = slot;
    }
}
