package com.niz.game.entity.recipes;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.JsonReader;
import com.niz.util.Data;
import com.niz.render.anim.Animations;
import com.niz.game.component.*;

public final class WorldRecipe {
    private WorldRecipe() {}

    public static void doorSprite(PooledEntity entity, float x, float y, int sprite) {
        entity.add(Position.class).pos.set(x, y);
        entity.add(SpriteStatic.class).s = Animations.doors[sprite];
        Body body = entity.add(Body.class);
        body.width = .5f;
        body.height = 1f;
        entity.add(SpriteIsMapTexture.class);
    }

    public static void roomDefinition(PooledEntity entity, FileHandle saved, int center) {
        RoomDefinition room = entity.add(RoomDefinition.class);
        if (saved.exists()) {
            Data.json.readFields(room, new JsonReader().parse(saved));
        } else {
            room.min.set(center, center);
            room.max.set(center + 1, center + 1);
            room.min9.set(room.min);
            room.max9.set(room.max);
        }
    }
}
