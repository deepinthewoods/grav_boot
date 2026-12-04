package com.niz;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Array;
import com.niz.game.GameEngine;
import com.niz.game.component.Body;
import com.niz.game.component.Position;
import com.niz.game.component.SpriteAnimation;
import com.niz.game.entity.EntityRestorer;
import com.niz.game.item.Item;
import com.niz.game.item.ItemDefinitions;
import com.niz.render.anim.Animations;
import com.niz.render.anim.RotatedAnimationLayer;
import com.niz.util.Data;
import com.niz.world.persistence.ChunkIO;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.File;
import java.io.IOException;

import static org.junit.jupiter.api.Assertions.*;

/** An item lying in a chunk is drawn through a sprite animation whose runtime state is not saved: restoring rebuilds it. */
class ItemRestoreTest extends HeadlessTest {
    @Test
    void anItemOnTheGroundIsDrawableAgainAfterASaveAndLoad(@TempDir File directory) throws IOException {
        Data.init(Gdx.files.local("../android/assets").child("allpal.png"));
        ItemDefinitions.initItemDefs();
        Animations.anim = new com.badlogic.gdx.utils.IntMap<>();
        RotatedAnimationLayer layer = new RotatedAnimationLayer(new TextureRegion[]{new TextureRegion()},
                new Vector2[]{new Vector2(1, 3)}, new int[360]);
        Animations.itemLayers[16] = Animations.itemSpinLayers[16] = layer;
        ChunkIO.init();

        GameEngine engine = new GameEngine();
        PooledEntity item = engine.createEntity();
        item.add(Position.class).pos.set(30.5f, 40.25f);
        item.add(Body.class);
        item.add(Item.class).set(16, 1, .5f);
        SpriteAnimation animation = item.add(SpriteAnimation.class);
        animation.initFor(layer, 123f);
        animation.restRotation = 123f; // AProjectile keeps this current while the item flies
        assertTrue(animation.hasStarted);
        engine.addEntity(item);

        FileHandle file = Gdx.files.absolute(new File(directory, "c_0_0.ent").getAbsolutePath());
        Array<Entity> saved = new Array<Entity>();
        saved.add(item);
        ChunkIO.writeEntities(file, saved);

        Array<PooledEntity> restored = new Array<PooledEntity>();
        ChunkIO.readEntities(file, engine, restored);
        assertEquals(1, restored.size);
        PooledEntity back = restored.get(0);
        SpriteAnimation again = back.getComponent(SpriteAnimation.class);
        assertTrue(again.hasStarted, "the animation runs again, so the item is drawn");
        assertEquals(1, again.guides.size, "with its spin guide");
        assertEquals(123f, again.getGuide(0).rotation, 0f, "at the rotation it was saved at");
        assertTrue(again.overriddenAnim.get(0));
        assertSame(layer, again.getLayer(0));
        assertEquals(16, back.getComponent(Item.class).id);

        // Publishing it is what makes it part of the world again.
        engine.removeEntity(item);
        EntityRestorer.publish(engine, back);
        assertSame(back, engine.getEntity(back.getId()));
        engine.dispose();
    }
}
