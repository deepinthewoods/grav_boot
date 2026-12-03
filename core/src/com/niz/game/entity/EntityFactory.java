package com.niz.game.entity;

import com.niz.game.item.ItemDefinitions;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.niz.game.pathfinding.AStar;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.g2d.Sprite;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Pools;
import com.niz.game.action.impl.ASelectedLight;
import com.niz.world.WorldDefinition;
import com.niz.game.action.core.Action;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.impl.ACameraFollowPlayer;
import com.niz.game.action.impl.AEnemy;
import com.niz.game.action.impl.AJumpCharSelect;
import com.niz.game.action.impl.APathfindingJumpAndHold;
import com.niz.game.action.impl.APathfindingPreRun;
import com.niz.world.mapgen.AAgentBuildMap;
import com.niz.world.mapgen.AGenerateEntities;
import com.niz.world.persistence.ALoadMap;
import com.niz.game.action.impl.path.AFollowPath;
import com.niz.render.anim.LayerGuide;
import com.niz.game.component.Agent;
import com.niz.game.component.Body;
import com.niz.game.component.CameraControl;
import com.niz.game.component.Door;
import com.niz.game.component.DragBlock;
import com.niz.game.component.DragController;
import com.niz.game.component.DragOption;
import com.niz.game.component.Inventory;
import com.niz.game.component.LevelEntrance;
import com.niz.game.component.Light;
import com.niz.game.component.LineBody;
import com.niz.world.map.Map;
import com.niz.game.component.MonsterSpawn;
import com.niz.game.component.Pathfind;
import com.niz.game.component.PathfinderPreLog;
import com.niz.game.component.Position;
import com.niz.game.component.Race;
import com.niz.game.component.TransientComponent;
import com.niz.game.component.WeaponSensor;
import com.niz.game.entity.recipes.CharacterRecipe;
import com.niz.game.entity.recipes.GibRecipe;
import com.niz.game.entity.recipes.ItemRecipe;
import com.niz.game.entity.recipes.PreviewRecipe;
import com.niz.game.entity.recipes.WorldRecipe;
import com.niz.game.item.Item;
import com.niz.world.map.MapSystem;

public final class EntityFactory {
    public record BlockPreview(long outline, long line) {}

    public static BlockPreview spawnBlockPreview(EngineNiz engine) {
        PooledEntity outline = engine.createEntity();
        PreviewRecipe.outline(outline);
        engine.addEntity(outline);
        PooledEntity line = engine.createEntity();
        PreviewRecipe.line(line);
        engine.addEntity(line);
        return new BlockPreview(outline.getId(), line.getId());
    }

    private static long publish(EngineNiz engine, PooledEntity entity) {
        engine.addEntity(entity);
        return entity.getId();
    }

    public static long spawnDoor(EngineNiz engine, float x, float y, GridPoint2 destination) {
        PooledEntity entity = engine.createEntity();
        WorldRecipe.doorSprite(entity, x, y, 0);
        entity.add(Door.class).endPoint.set(destination);
        return publish(engine, entity);
    }

    public static long spawnDoorArrival(EngineNiz engine, float x, float y) {
        PooledEntity entity = engine.createEntity();
        WorldRecipe.doorSprite(entity, x, y, 1);
        return publish(engine, entity);
    }

    public static long spawnLevelExit(EngineNiz engine, float x, float y, int nextLevel) {
        PooledEntity entity = engine.createEntity();
        WorldRecipe.doorSprite(entity, x, y, 1);
        entity.add(Door.class).nextZLevel = nextLevel;
        return publish(engine, entity);
    }

    public static long spawnLevelEntrance(EngineNiz engine, float x, float y) {
        PooledEntity entity = engine.createEntity();
        entity.add(Position.class).pos.set(x, y);
        entity.add(LevelEntrance.class);
        return publish(engine, entity);
    }

    public static long spawnRoomMarker(EngineNiz engine, float x, float y) {
        // Room-authored markers have historically been position-only.
        PooledEntity entity = engine.createEntity();
        entity.add(Position.class).pos.set(x, y);
        return publish(engine, entity);
    }

    public static long spawnSpawnMarker(EngineNiz engine, float x, float y, int level) {
        PooledEntity entity = engine.createEntity();
        entity.add(MonsterSpawn.class).z = level;
        entity.add(Position.class).pos.set(x, y);
        return publish(engine, entity);
    }

    public static final int CHAR_SELECT_SPACING = 4;

    private final Race[] charSelectRaces, pathfindingRaces;
    private final Inventory[] charSelectInventories, pathfindingInventories;

    public static final int CHAR_SELECT_CHARACTERS = 6;
    private static final int PATHFINDING_COUNT = 32;

    public EntityFactory(EngineNiz engine){
        charSelectRaces = new Race[CHAR_SELECT_CHARACTERS];
        for (int i = 0; i < charSelectRaces.length; i++){
            charSelectRaces[i] = engine.createComponent(Race.class);
        }

        java.util.Arrays.fill(charSelectRaces[3].raceID, Race.RAPTOR);
        java.util.Arrays.fill(charSelectRaces[2].raceID, Race.WOLF);
        java.util.Arrays.fill(charSelectRaces[1].raceID, Race.RED_DRAGON);

        charSelectInventories = new Inventory[CHAR_SELECT_CHARACTERS];
        for (int i = 0; i < charSelectInventories.length; i++){
            Inventory inv = engine.createComponent(Inventory.class);
            charSelectInventories[i] = inv;

            inv.addItem(ItemDefinitions.defs.get(14), 232);
            inv.addItem(ItemDefinitions.defs.get(15), 232);
            inv.addItem(ItemDefinitions.defs.get(16), 232);
            inv.addItem(ItemDefinitions.defs.get(17), 23);
            inv.addItem(ItemDefinitions.defs.get(18), 23);
            inv.addItem(ItemDefinitions.defs.get(19), 23);
            inv.addItem(ItemDefinitions.defs.get(20), 32);
            inv.addItem(ItemDefinitions.defs.get(24), 23);
            inv.addItem(ItemDefinitions.defs.get(22), 23);

            inv.addItem(ItemDefinitions.defs.get(32), 100);
            inv.addItem(ItemDefinitions.defs.get(33), 192);
            inv.addItem(ItemDefinitions.defs.get(34), 197);
        }

        pathfindingRaces = new Race[PATHFINDING_COUNT];
        pathfindingInventories = new Inventory[PATHFINDING_COUNT];
        for (int i = 0; i < pathfindingInventories.length; i++){
            Inventory inv = engine.createComponent(Inventory.class);
            pathfindingInventories[i] = inv;
            inv.addItem(16, 6);
        }
        for (int i = 0; i < pathfindingRaces.length; i++){
            pathfindingRaces[i] = engine.createComponent(Race.class);
        }

    }

    public enum MobSpawnType {SMALL, MEDIUM, MINOR_BOSS, BOSS, SIDE_BOSS}

    private static PooledEntity character(EngineNiz engine) {
        PooledEntity entity = engine.createEntity();
        CharacterRecipe.body(entity);
        return entity;
    }

    public static long spawnCharacterBody(EngineNiz engine) {
        return publish(engine, character(engine));
    }

    public static long spawnCamera(EngineNiz engine) {
        PooledEntity camera = engine.createEntity();
        camera.add(CameraControl.class);
        camera.add(Position.class);
        camera.add(ActionList.class).addToEnd(new ACameraFollowPlayer());
        camera.add(TransientComponent.class);
        return publish(engine, camera);
    }

    public void makeLevelSelection(EngineNiz engine) {
        for (int i = 0; i < CHAR_SELECT_CHARACTERS; i++) spawnSelectCandidate(engine, i);
        spawnSelectionLight(engine);
        for (int i = 0; i < 4; i++) spawnPathProbe(engine, i, APathfindingJumpAndHold.NORMAL_JUMP);
        for (int i = 0; i < 4; i++) spawnPathProbe(engine, i, APathfindingJumpAndHold.WALLJUMP_FORWARD);
    }

    public long spawnSelectCandidate(EngineNiz engine, int index) {
        PooledEntity entity = character(engine);
        CharacterRecipe.appearance(entity, charSelectRaces[index], charSelectInventories[index]);
        entity.getComponent(Position.class).pos.set(index*CHAR_SELECT_SPACING + 16 + CHAR_SELECT_SPACING / 2, 2);
        entity.getComponent(ActionList.class).addToStart(AJumpCharSelect.class);
        DragOption drag = entity.add(DragOption.class);
        drag.spacing = CHAR_SELECT_CHARACTERS * CHAR_SELECT_SPACING;
        drag.selected = index == 0;
        drag.disabled = !drag.selected;
        return publish(engine, entity);
    }

    private static long spawnSelectionLight(EngineNiz engine) {
        PooledEntity entity = engine.createEntity();
        entity.add(Light.class);
        entity.add(ActionList.class).addToStart(new ASelectedLight());
        entity.add(Position.class);
        return publish(engine, entity);
    }

    public long spawnPathProbe(EngineNiz engine, int index, int type) {
        PooledEntity entity = character(engine);
        CharacterRecipe.appearance(entity, pathfindingRaces[index], pathfindingInventories[index]);
        entity.getComponent(Position.class).pos.set(1.5f, AStar.PATHFINDING_INITIAL_Y_OFFSET+4);
        APathfindingPreRun run = Pools.obtain(APathfindingPreRun.class);
        run.index = index | type;
        entity.getComponent(ActionList.class).addToStart(run);
        entity.add(PathfinderPreLog.class);
        entity.add(Light.class);
        entity.getComponent(Body.class).height = .01f;
        return publish(engine, entity);
    }

    public static long spawnMob(EngineNiz engine, float x, float y) {
        PooledEntity entity = character(engine);
        ActionList actions = entity.getComponent(ActionList.class);
        actions.addToStart(AFollowPath.class);
        actions.addToStart(AEnemy.class);
        entity.add(Race.class);
        entity.getComponent(Position.class).pos.set(x, y);
        return publish(engine, entity);
    }

    public static PooledEntity mapGenerationWorker(EngineNiz engine, Map map, int bit, int z, WorldDefinition def) {
        AAgentBuildMap build = new AAgentBuildMap();
        build.bit = bit;
        build.map = map;
        build.z = z;
        build.after = createEntityGenerationAgent(map, def, z);
        PooledEntity worker = worker(engine, build);
        worker.add(Position.class);
        return worker;
    }

    // Workers execute on WorkerSystem's queue, outside the gameplay engine.
    public static PooledEntity worker(EngineNiz engine, Action action) {
        PooledEntity entity = engine.createEntity();
        entity.add(ActionList.class).addToStart(action);
        return entity;
    }

    public static PooledEntity mapLoadWorker(EngineNiz engine, ALoadMap load) {
        PooledEntity worker = worker(engine, load);
        worker.add(Position.class);
        worker.add(Agent.class);
        return worker;
    }

    private static Action createEntityGenerationAgent(
            Map map, WorldDefinition worldDef, int z) {
        AGenerateEntities abuild = new AGenerateEntities();
        abuild.z = z;
        abuild.map = map;
        abuild.def = worldDef;
        return abuild;
    }

    public static long spawnProjectile(EngineNiz engine, LayerGuide guide, Vector2 origin, int frame, Item item, float angle) {
        PooledEntity entity = engine.createEntity();
        ItemRecipe.projectile(entity, guide, origin, frame, item, angle);
        return publish(engine, entity);
    }

    public static long spawnPlacement(EngineNiz engine, LayerGuide guide, Vector2 origin, int frame, int itemID,
                                      GridPoint2 target, int blockID) {
        PooledEntity entity = engine.createEntity();
        ItemRecipe.placement(entity, guide, origin, frame, itemID, target, blockID);
        return publish(engine, entity);
    }

    public static long spawnSlashSensor(EngineNiz engine, int guideLayer, int limbIndex, int itemID) {
        PooledEntity entity = engine.createEntity();
        WeaponSensor sensor = entity.add(WeaponSensor.class);
        sensor.parent = entity.getId();
        sensor.guideLayer = guideLayer;
        sensor.limbIndex = limbIndex;
        sensor.itemID = itemID;
        entity.add(Position.class);
        entity.add(LineBody.class);
        return publish(engine, entity);
    }

    public static long spawnMapChunk(EngineNiz engine, Map map, MapSystem mapSystem) {
        PooledEntity entity = engine.createEntity();
        map.mapEntity = entity;
        map.mapSystem = mapSystem;
        entity.add(map);
        return publish(engine, entity);
    }

    public static long spawnDragHandle(EngineNiz engine, int type, GridPoint2 corner) {
        PooledEntity entity = engine.createEntity();
        entity.add(DragBlock.class).type = type;
        entity.add(Position.class).pos.set(corner.x, corner.y);
        return publish(engine, entity);
    }

    public static long spawnDragger(EngineNiz engine) {
        PooledEntity entity = engine.createEntity();
        DragController drag = entity.add(DragController.class);
        drag.min = 16;
        drag.max = CHAR_SELECT_SPACING * CHAR_SELECT_CHARACTERS + 16;
        entity.add(Position.class).pos.set(16 + CHAR_SELECT_SPACING * .5f, 1);
        return publish(engine, entity);
    }

    public static void requestPath(EngineNiz engine, Entity player, int x, int y) {
        Pathfind path = engine.createComponent(Pathfind.class);
        path.targetX = x;
        path.targetY = y;
        player.add(path);
    }

    public static long spawnRoomDefinition(EngineNiz engine, FileHandle saved, int center) {
        PooledEntity entity = engine.createEntity();
        WorldRecipe.roomDefinition(entity, saved, center);
        return publish(engine, entity);
    }

    public static long spawnGib(EngineNiz engine, Sprite sprite, float x, float y, int w, int h,
                                boolean mapTexture, Class<? extends Action> action, int itemID) {
        PooledEntity entity = engine.createEntity();
        GibRecipe.build(entity, sprite, x, y, w, h, mapTexture, action, itemID);
        return publish(engine, entity);
    }

}
