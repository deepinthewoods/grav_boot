package com.niz.game.physics;

import com.badlogic.ashley.core.Entity;

public interface CollisionFilter {
    boolean shouldCollide(Entity entity, int block, int side);
}
