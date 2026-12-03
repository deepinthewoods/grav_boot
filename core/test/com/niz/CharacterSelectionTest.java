package com.niz;

import com.niz.game.GameEngine;
import com.niz.game.Input;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.signals.Listener;
import com.niz.game.component.Control;
import com.niz.game.component.DragOption;
import com.niz.game.component.Inventory;
import com.niz.game.component.Race;
import com.niz.game.system.RaceSystem;
import com.niz.game.component.Position;
import com.niz.game.commands.CommandSystem;
import com.niz.game.system.DragControllerSystem;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CharacterSelectionTest extends HeadlessTest {
    @Test
    void rapidTouchEdgesReachSuccessiveSimulationTicksInOrder() {
        GameEngine engine = new GameEngine();
        Control control = new Control();
        engine.screenInput.button(Input.JUMP, true);
        engine.screenInput.button(Input.JUMP, false);
        engine.screenInput.button(Input.WALK_LEFT, true);
        engine.screenInput.apply(control);
        engine.screenInput.apply(control);
        assertTrue(control.pressed[Input.JUMP]);
        assertFalse(control.pressed[Input.WALK_LEFT]);
        engine.tick++;
        engine.screenInput.apply(control);
        assertFalse(control.pressed[Input.JUMP]);
        assertTrue(control.pressed[Input.WALK_LEFT]);
        assertFalse(engine.screenInput.hasPendingInput());
    }

    @Test
    void queuedPaperdollCopiesTheSelectionBeforeTheNextTick() {
        GameEngine engine = new GameEngine();
        engine.addSystem(new CommandSystem(engine.commandQueue));
        RaceSystem races = new RaceSystem();
        engine.addSystem(races);
        Race race = new Race();
        Inventory inventory = new Inventory();
        Entity player = new Entity().add(race).add(inventory);
        engine.addEntity(player);
        int[] selection = new int[Race.TOTAL_BODY_PARTS];
        selection[Race.HEAD] = Race.WOLF;
        engine.commands.populatePaperdoll(player.getId(), selection);
        selection[Race.HEAD] = Race.RAPTOR;
        assertEquals(Race.HUMAN, race.raceID[Race.HEAD]);
        engine.update(0);
        assertEquals(Race.WOLF, race.raceID[Race.HEAD]);
        assertTrue(race.dirtyLayers);
        assertTrue(inventory.dirtyLimbs);
        engine.removeSystem(races);
    }

    @Test
    void bothInitialAndQueuedSelectionsReferToAnAddedSelectedEntity() {
        GameEngine engine = new GameEngine();
        engine.addSystem(new CommandSystem(engine.commandQueue));
        DragControllerSystem choices = new DragControllerSystem();
        engine.addSystem(choices);
        Entity first = new Entity().add(new Position()).add(new DragOption());
        first.getComponent(DragOption.class).selected = true;
        Entity second = new Entity().add(new Position()).add(new DragOption());
        List<Long> seen = new ArrayList<>();
        Listener<Long> selection = (signal, id) -> {
            assertSame(engine.getEntity(id), choices.getSelectedPlayerEntity());
            seen.add(id);
        };
        engine.events.selectedCharacterChanged.add(selection);
        try {
            engine.addEntity(first);
            engine.addEntity(second);
            engine.commands.selectCharacter(second.getId());
            assertEquals(List.of(first.getId()), seen);
            engine.update(0);
            assertEquals(List.of(first.getId(), second.getId()), seen);
            assertFalse(first.getComponent(DragOption.class).selected);
        } finally {
            engine.events.selectedCharacterChanged.remove(selection);
            engine.removeSystem(choices);
        }
    }
}
