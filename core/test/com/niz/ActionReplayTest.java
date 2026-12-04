package com.niz;

import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.IntMap;
import com.niz.app.Main;
import com.niz.app.Simulation;
import com.niz.game.GameEngine;
import com.niz.game.Input;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.core.LimbAction;
import com.niz.game.action.impl.ADoNothing;
import com.niz.game.action.impl.ANotRun;
import com.niz.game.action.impl.APlaceAnimation;
import com.niz.game.action.impl.AStand;
import com.niz.game.action.impl.AUseInventory;
import com.niz.game.component.*;
import com.niz.game.system.ActionSystem;
import com.niz.render.anim.AnimSet;
import com.niz.render.anim.Animations;
import com.niz.game.item.Doing;
import com.niz.world.blocks.Blocks;
import com.niz.world.map.Map;
import com.niz.world.map.OverworldSystem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ActionReplayTest extends HeadlessTest {
    @Test
    void fixedTicksMatchAtAllFrameRates() {
        String[] baseline = Gdx.files.local("test/fixtures/action-replay-before.txt").readString().trim().split("\\R");
        List<String> expected = new ArrayList<>();
        for (int i = 1; i < baseline.length; i++) {
            String[] fields = baseline[i].split(" ", 8);
            expected.add(fields[0] + " " + fields[1] + " " + fields[2] + " " + fields[3]
                    + " " + i * Main.timeStep + " " + fields[7]);
        }
        assertEquals(256, expected.size());
        for (int fps : new int[] {30, 60, 120}) {
            assertEquals(expected, replay(fps), fps + " fps");
        }
    }

    @Test
    void inventoryTouchOnlyReservesALimbOnATick() {
        GameEngine engine = Simulation.headless(Gdx.files.local("../android/assets"));
        Class<? extends LimbAction>[][] previous = Race.limbThrowActions;
        try {
            PooledEntity player = engine.createEntity();
            Control control = player.add(Control.class);
            Race race = player.add(Race.class);
            player.add(Inventory.class);
            @SuppressWarnings("unchecked")
            Class<? extends LimbAction>[][] types = new Class[Doing.TYPE_NOTHING + 1][1];
            types[Doing.TYPE_NOTHING][0] = ADoNothing.class;
            race.setLimbActions(types);
            ActionList actions = player.add(ActionList.class);
            actions.addToEnd(new AUseInventory());
            engine.addEntity(player);
            engine.update(Main.timeStep);
            control.pressed[Input.SCREEN_TOUCH] = true;
            engine.getSystem(ActionSystem.class).updateRender(1f / 120);
            assertEquals(1, actions.size());
            assertEquals(0, race.limbTotals[0]);
            engine.update(Main.timeStep);
            assertTrue(actions.containsAction(ADoNothing.class));
            assertEquals(1, race.limbTotals[0]);
            engine.update(Main.timeStep);
            assertEquals(1, actions.size());
            assertEquals(0, race.limbTotals[0]);
        } finally {
            Race.limbThrowActions = previous;
            engine.dispose();
        }
    }

    private List<String> replay(int fps) {
        GameEngine engine = Simulation.headless(Gdx.files.local("../android/assets"));
        IntMap<AnimSet> previousSets = Animations.anim;
        if (previousSets == null) Animations.anim = new IntMap<>();
        AnimSet previous = SpriteAnimation.anims;
        try {
            SpriteAnimation.anims = new AnimSet();
            Map map = new Map(256, 256);
            for (int x = 0; x < map.width; x++) map.set(x, 0, Blocks.STONE);
            for (int y = 1; y < 8; y++) map.set(6, y, Blocks.STONE);
            engine.getSystem(OverworldSystem.class).onFinishedMap(0, 0, map);
            PooledEntity player = engine.createEntity();
            player.add(Player.class);
            player.add(SpriteAnimation.class);
            Body body = player.add(Body.class);
            body.width = .3f;
            body.height = .5f;
            player.add(OnMap.class).map = map;
            player.add(CollidesWithMap.class);
            Physics physics = player.add(Physics.class);
            physics.onGround = true;
            Position position = player.add(Position.class);
            position.pos.set(5, 1.5f);
            Control control = player.add(Control.class);
            MovementData movement = player.add(MovementData.class);
            movement.run_force = movement.jump_x_force = 24;
            movement.jump_impulse = 8;
            movement.hasWallSlide = true;
            ActionList actions = player.add(ActionList.class);
            actions.addToEnd(new ANotRun());
            actions.addToEnd(new AStand());
            engine.addEntity(player);
            List<String> trace = new ArrayList<>();
            float frame = 1f / fps;
            float accum = 0;
            while (engine.tick < 256) {
                engine.getSystem(ActionSystem.class).updateRender(frame);
                accum += frame;
                while (accum > Main.timeStep && engine.tick < 256) {
                    accum -= Main.timeStep;
                    long tick = ++engine.tick;
                    control.pressed[Input.WALK_RIGHT] = tick >= 5 && tick < 80;
                    control.pressed[Input.JUMP] = tick >= 16 && tick < 40;
                    control.pressed[Input.WALK_LEFT] = tick >= 96 && tick < 180;
                    // Exercise placement from the block-flight action onward without a sprite atlas.
                    if (tick == 128) {
                        PooledEntity block = engine.createEntity();
                        block.add(Position.class);
                        APlaceAnimation place = new APlaceAnimation();
                        place.start.set(position.pos);
                        place.target.set(8, 1);
                        place.end.set(8.5f, 1.5f);
                        place.val = Blocks.STONE;
                        place.lerpTime = .125f;
                        block.add(ActionList.class).addToEnd(place);
                        engine.addEntity(block);
                    }
                    engine.update(Main.timeStep);
                    trace.add(tick + " " + position.pos.x + " " + position.pos.y + " "
                            + map.get(8, 1) + " " + actions.currentTime + " " + actions.toString().trim());
                }
            }
            assertEquals(Blocks.STONE, map.get(8, 1));
            return trace;
        } finally {
            engine.dispose();
            SpriteAnimation.anims = previous;
            Animations.anim = previousSets;
        }
    }
}
