package com.niz.game.entity.recipes;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.math.*;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.impl.APlaceAnimation;
import com.niz.game.action.impl.AProjectile;
import com.niz.render.anim.*;
import com.niz.game.component.*;
import com.niz.game.item.Item;

public final class ItemRecipe {
    private ItemRecipe() {}

    private static Position animatedItem(PooledEntity entity, LayerGuide guide, Vector2 origin, int frame, int itemID) {
        SpriteAnimation animation = entity.add(SpriteAnimation.class);
        animation.alignWithBodyBottom = false;
        RotatedAnimationLayer spin = Animations.itemSpinLayers[itemID];
        animation.initFor(spin, guide.rotation);
        Position position = entity.add(Position.class);
        position.pos.set(spin.offsets[frame]).sub(Animations.itemLayers[itemID].offsets[frame]).add(guide).add(origin);
        Body body = entity.add(Body.class);
        body.width = .0005f;
        body.height = .0005f;
        return position;
    }

    public static void projectile(PooledEntity entity, LayerGuide guide, Vector2 origin, int frame, Item item, float angle) {
        animatedItem(entity, guide, origin, frame, item.id);
        Physics physics = entity.add(Physics.class);
        physics.limit.set(10000, 10000, 1000);
        physics.vel.set(25, 0).rotate(angle);
        AProjectile projectile = new AProjectile();
        projectile.rotationSpeed = 1200;
        entity.add(ActionList.class).addToStart(projectile);
        entity.add(item);
        entity.add(Buckets.class);
        entity.add(LineBody.class);
        entity.add(CollidesWithMap.class);
        entity.add(OnMap.class);
        entity.add(Light.class);
    }

    public static void placement(PooledEntity entity, LayerGuide guide, Vector2 origin, int frame, int itemID,
                                 GridPoint2 target, int blockID) {
        Position position = animatedItem(entity, guide, origin, frame, itemID);
        APlaceAnimation placement = new APlaceAnimation();
        placement.itemID = itemID;
        placement.target.set(target);
        placement.start.set(position.pos);
        placement.end.set(target.x+.5f, target.y+.5f);
        placement.val = blockID;
        placement.lerpTime = .25f;
        entity.add(ActionList.class).addToStart(placement);
    }
}
