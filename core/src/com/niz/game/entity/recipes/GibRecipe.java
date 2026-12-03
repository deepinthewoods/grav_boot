package com.niz.game.entity.recipes;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Pools;
import com.niz.game.action.core.*;
import com.niz.game.component.*;
import com.niz.game.item.Item;

public final class GibRecipe {
    private GibRecipe() {}

    public static void build(PooledEntity entity, Sprite sprite, float x, float y, int w, int h,
                             boolean mapTexture, Class<? extends Action> action, int itemID) {
        entity.add(Position.class).pos.set(x, y);
        Physics physics = entity.add(Physics.class);
        physics.vel.set(MathUtils.random(-3f, 3f), MathUtils.random(5f, 15f));
        physics.limit.set(10, 10, 10);
        Body body = entity.add(Body.class);
        body.width = w/32f;
        body.height = h/32f;
        ActionList actions = entity.add(ActionList.class);
        if (action != null) actions.addToStart(Pools.obtain(action));
        if (mapTexture) entity.add(SpriteIsMapTexture.class);
        entity.add(SpriteStatic.class).s = sprite;
        entity.add(CollidesWithMap.class);
        entity.add(OnMap.class);
        Item item = entity.add(Item.class);
        item.set(itemID, w * h, 1f);
        item.hash = Inventory.nextHash();
    }
}
