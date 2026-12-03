package com.niz.game.entity.recipes;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.impl.*;
import com.niz.game.action.impl.path.AWaitForPath;
import com.niz.game.component.*;

public final class CharacterRecipe {
    private CharacterRecipe() {}

    public static void body(PooledEntity entity) {
        entity.add(Position.class).pos.set(250, 4);
        entity.add(Physics.class).bodyTypeID = 1;
        entity.add(SpriteAnimation.class);
        ActionList actions = entity.add(ActionList.class);
        actions.addToStart(new AWaitForPath());
        actions.addToStart(new AUseInventory());
        actions.addToStart(new AHold());
        actions.addToStart(new ANotRun());
        actions.addToStart(new ATailControl());
        entity.add(Control.class);
        entity.add(MovementData.class).hasWallSlide = true;
        entity.add(Buckets.class);
        Body body = entity.add(Body.class);
        body.width = .325f;
        body.height = .375f;
        entity.add(CollidesWithMap.class);
        entity.add(BitmaskedCollisions.class).startBit = 10;
        entity.add(Health.class);
        entity.add(Inventory.class);
        entity.add(OnMap.class);
    }

    public static void appearance(PooledEntity entity, Race template, Inventory loadout) {
        Race race = entity.add(Race.class);
        System.arraycopy(template.raceID, 0, race.raceID, 0, race.raceID.length);
        race.dirtyLayers = true;
        entity.getComponent(Inventory.class).copyFrom(loadout);
    }
}
