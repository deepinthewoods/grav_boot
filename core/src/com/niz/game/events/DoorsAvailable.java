package com.niz.game.events;

import com.badlogic.gdx.utils.LongArray;

/** Ordered door choices for one player. The HUD labels choices by index. */
public final class DoorsAvailable {
    public final long playerId;
    private final LongArray ids;

    public DoorsAvailable(long playerId, LongArray doors) {
        this.playerId = playerId;
        ids = new LongArray(doors);
    }

    public int size() {
        return ids.size;
    }

    public long doorId(int index) {
        return ids.get(index);
    }

    public boolean matches(LongArray doors) {
        return ids.equals(doors);
    }
}
