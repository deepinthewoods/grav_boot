package com.niz.game.physics;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Entity;
import com.niz.game.component.BitmaskedCollisions;

public final class BitmaskedCollisionFilter implements CollisionFilter {
    private final ComponentMapper<BitmaskedCollisions> masks = ComponentMapper.getFor(BitmaskedCollisions.class);

    @Override
    public boolean shouldCollide(Entity entity, int block, int side) {
        BitmaskedCollisions mask = masks.get(entity);
        return mask == null || ((block << (mask.startBit * 3)) & 1) == 0;
    }
}
