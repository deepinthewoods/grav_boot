package com.niz.physics;

import com.badlogic.ashley.core.Entity;

public interface CollisionFilter {
    boolean shouldCollide(Entity entity, int block, int side);
}
