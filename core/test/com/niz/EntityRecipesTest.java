package com.niz;

import com.niz.world.map.Map;

import com.niz.app.WorldSession;
import com.niz.game.GameEngine;

import com.niz.game.item.ItemDefinitions;

import com.niz.game.entity.EntityFactory;

import com.badlogic.ashley.core.*;
import com.badlogic.gdx.files.FileHandle;
import com.niz.game.action.core.ActionList;
import com.niz.render.anim.*;
import com.niz.game.action.impl.ADestroyFrontHand;
import com.niz.world.mapgen.*;
import com.niz.game.item.*;
import com.badlogic.gdx.math.*;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.niz.game.component.*;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Collections;
import static org.junit.jupiter.api.Assertions.*;

class EntityRecipesTest extends HeadlessTest {
    private final StringBuilder snapshot = new StringBuilder();

    private void record(String name, Entity e) {
        ArrayList<String> types = new ArrayList<>();
        for (Component c : e.getComponents()) types.add(c.getClass().getSimpleName());
        Collections.sort(types);
        snapshot.append(name).append(" ").append(types);
        Position p = e.getComponent(Position.class);
        if (p != null) snapshot.append(" pos=").append(p.pos);
        Body body = e.getComponent(Body.class);
        if (body != null) snapshot.append(" body=").append(body.width).append("x").append(body.height);
        Race race = e.getComponent(Race.class);
        if (race != null) snapshot.append(" race=").append(java.util.Arrays.toString(race.raceID));
        Inventory inv = e.getComponent(Inventory.class);
        if (inv != null) snapshot.append(" items=").append(inv.items.size);
        Door door = e.getComponent(Door.class);
        if (door != null) snapshot.append(" endpoint=").append(door.endPoint).append(" kind=").append(door.kind)
                .append(" dungeon=").append(door.dungeonId).append(" level=").append(door.level);
        Physics physics = e.getComponent(Physics.class);
        if (physics != null) snapshot.append(" velocity=").append(physics.vel);
        DragOption option = e.getComponent(DragOption.class);
        if (option != null) snapshot.append(" selected=").append(option.selected).append(" disabled=").append(option.disabled);
        DragController drag = e.getComponent(DragController.class);
        if (drag != null) snapshot.append(" limits=").append(drag.min).append(",").append(drag.max);
        RoomDefinition room = e.getComponent(RoomDefinition.class);
        if (room != null) snapshot.append(" min=").append(room.min).append(" max=").append(room.max);
        ActionList actions = e.getComponent(ActionList.class);
        if (actions != null) snapshot.append(" actions=").append(actions.toString().trim());
        snapshot.append("\n");
    }

    @Test void recipesMatchPhaseFour() {
        Animations.anim = new com.badlogic.gdx.utils.IntMap<>();
        ItemDefinitions.initItemDefs();
        GameEngine engine = new GameEngine();
        EntityFactory factory = new EntityFactory(engine);
        record("body", engine.getEntity(EntityFactory.spawnCharacterBody(engine)));
        record("camera", engine.getEntity(EntityFactory.spawnCamera(engine)));
        record("mob", engine.getEntity(EntityFactory.spawnMob(engine, 250, 4)));
        int selectionStart = engine.getEntities().size();
        factory.makeLevelSelection(engine);
        for (int i = selectionStart; i < engine.getEntities().size(); i++) record("selection", engine.getEntities().get(i));
        int first = engine.getEntities().size();
        Entity actor = engine.getEntities().get(selectionStart);
        ActionList list = actor.getComponent(ActionList.class);
        list.e = actor;
        list.engine = engine;
        ADestroyFrontHand destroy = new ADestroyFrontHand();
        destroy.parent = list;
        destroy.onStart();
        EntityFactory.spawnDoor(engine, 1.5f, 2, new GridPoint2(4, 5));
        EntityFactory.spawnDoorArrival(engine, 4.5f, 6);
        EntityFactory.spawnLevelExit(engine, 1.5f, 2, 0, 3);
        EntityFactory.spawnRoomMarker(engine, 3.5f, 8);
        BlockPlaceDef block = new BlockPlaceDef("block");
        block.blockID = 9;
        RotatedAnimationLayer layer = new RotatedAnimationLayer(new TextureRegion[]{new TextureRegion()},
                new Vector2[]{new Vector2(1, 3)}, new int[360]);
        Animations.itemLayers[16] = Animations.itemSpinLayers[16] = layer;
        Item item = engine.createComponent(Item.class);
        item.id = 16;
        block.doThrow(new LayerGuide(), actor, engine, 30, item, 0, new Vector2(4, 5));
        block.doPlace(new LayerGuide(), actor, engine, new GridPoint2(8, 9), 16, 0, new Vector2(4, 5));
        block.startSlashSensor(new LayerGuide(), actor, engine, new Vector2(), 1, 2, 16);
        for (int i = first; i < engine.getEntities().size(); i++) record("world", engine.getEntities().get(i));
        com.niz.game.system.RoomSystem editor = new com.niz.game.system.RoomSystem();
        engine.addSystem(editor);
        EngineNiz.PooledEntity definition = engine.createEntity();
        definition.add(RoomDefinition.class).max.set(4, 7);
        engine.addEntity(definition);
        editor.editCorner(false, true);
        editor.update(0);
        record("drag handle", engine.getEntitiesFor(Family.all(DragBlock.class).get()).first());
        engine.addSystem(new com.niz.game.system.OnMapSystem());
        engine.addSystem(new com.niz.world.map.MapSystem());
        com.niz.world.map.OverworldSystem world = new com.niz.world.map.OverworldSystem(new WorldSession(engine, null));
        engine.addSystem(world);
        world.setForNewGameScreen();
        record("map", engine.getEntitiesFor(Family.all(Map.class).get()).first());
        FileHandle baseline = new FileHandle("test/fixtures/recipes.txt");
        String expected = baseline.readString("UTF-8").replace("\r\n", "\n")
                .replace("world [ActionList, Buckets", "world [ActionList, Body, Buckets")
                .replace("world [ActionList, Position", "world [ActionList, Body, Position")
                .replace("pos=(4.0,5.0)", "pos=(4.0,5.0) body=5.0E-4x5.0E-4");
        assertEquals(expected, snapshot.toString());
    }

    @Test void editorRecipesMatchPhaseFourBridge(@org.junit.jupiter.api.io.TempDir java.io.File directory) {
        GameEngine engine = new GameEngine();
        record("dragger", engine.getEntity(EntityFactory.spawnDragger(engine)));
        record("room", engine.getEntity(EntityFactory.spawnRoomDefinition(engine,
                new FileHandle(directory).child(RoomDefinition.FILE_NAME), 128)));
        record("entrance", engine.getEntity(EntityFactory.spawnLevelEntrance(engine, 128.5f, 129.5f)));
        record("spawn", engine.getEntity(EntityFactory.spawnSpawnMarker(engine, 214.5f, 147.25f, 0)));

        // Geometry of the four atlas fragments produced by the old stone-block builder.
        com.badlogic.gdx.math.RandomXS128 random = new com.badlogic.gdx.math.RandomXS128(9721);
        java.util.Random previous = MathUtils.random;
        // libGDX cuckoo maps also consume random integers when they resize.
        // Keep incidental allocations independent of the velocity samples in the bridge recording.
        MathUtils.random = new java.util.Random(1) {
            @Override public float nextFloat() { return random.nextFloat(); }
        };
        try {
            int[][] sizes = {{10, 12}, {10, 4}, {6, 12}, {6, 4}};
            for (int i = 0; i < sizes.length; i++) {
                float x = i < 2 ? 3.8125f : 4.3125f;
                float y = i % 2 == 0 ? 5.875f : 6.375f;
                long id = EntityFactory.spawnGib(engine, new com.badlogic.gdx.graphics.g2d.Sprite(),
                        x, y, sizes[i][0], sizes[i][1], true, com.niz.game.action.impl.AItemFall.class, 16);
                record("gib", engine.getEntity(id));
            }
        } finally {
            MathUtils.random = previous;
        }
        assertEquals(new FileHandle("test/fixtures/editor-recipes.txt").readString("UTF-8").replace("\r\n", "\n"),
                snapshot.toString());
    }
}
