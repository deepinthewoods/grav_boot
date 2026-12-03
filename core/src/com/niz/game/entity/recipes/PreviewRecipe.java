package com.niz.game.entity.recipes;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.niz.game.component.*;

public final class PreviewRecipe {
    private PreviewRecipe() {}

    public static void outline(PooledEntity entity) {
        entity.add(Position.class).pos.set(-1000, -1000);
        entity.add(BlockOutline.class);
    }

    public static void line(PooledEntity entity) {
        entity.add(Position.class).pos.set(-1000, -1000);
        entity.add(BlockLine.class);
    }
}
