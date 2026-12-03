package com.niz;

import com.badlogic.ashley.core.Entity;
import com.niz.game.action.core.Action;
import com.niz.game.action.impl.APlaceBackHand;
import com.niz.game.component.Race;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.core.BlankAction;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ActionListTest {
    private final ActionList actions = new ActionList();

    @Test
    void emptyListSupportsLookupAndRemoval() {
        assertFalse(actions.containsAction(Action.class));
        assertNull(actions.getAction(Action.class));
        actions.remove(Action.class);
        actions.clear();
        assertEquals(0, actions.size());
    }

    @Test
    void lookupAndRemovalSelectTheFirstAssignableAction() {
        Probe child = new Probe();
        BlankAction base = new BlankAction();
        actions.addToEnd(child);
        actions.addToEnd(base);

        assertTrue(actions.containsAction(BlankAction.class));
        assertSame(child, actions.getAction(BlankAction.class));
        actions.remove(BlankAction.class);
        assertSame(base, actions.getAction(BlankAction.class));
        assertFalse(actions.containsAction(Probe.class));
        assertNull(actions.getAction(Probe.class));
        actions.remove(Probe.class);
        assertSame(base, actions.getAction(BlankAction.class));
    }

    @Test
    void blockerAtStartSkipsOnlyLaterActionsInItsLane() {
        Probe blocked = new Probe();
        blocked.lanes = Action.LANE_BUILD;
        Probe independent = new Probe();
        independent.lanes = Action.LANE_PATH;
        Probe blocker = new Probe();
        blocker.lanes = Action.LANE_BUILD;
        blocker.isBlocking = true;

        actions.addToEnd(blocked);
        actions.addToEnd(independent);
        actions.addToStart(blocker);
        actions.update(.25f);
        assertEquals(1, blocker.updates);
        assertEquals(0, blocked.updates);
        assertEquals(1, independent.updates);

        blocker.isBlocking = false;
        actions.update(.25f);
        assertEquals(1, blocked.updates);
    }

    @Test
    void removeAndClearEndEachActionOnce() {
        Probe removed = new Probe();
        Probe cleared = new Probe();
        actions.addToEnd(removed);
        actions.addToEnd(cleared);
        actions.update(.25f);
        actions.remove(Probe.class);
        actions.clear();
        assertEquals(0, actions.size());
        assertEquals(1, removed.ends);
        assertEquals(1, cleared.ends);
    }

    @Test
    void renderCannotStartOrFinishActionsOrAdvanceTime() {
        Probe action = new Probe();
        actions.addToEnd(action);
        actions.updateRender(1f);
        assertEquals(0, action.starts);
        assertEquals(0f, actions.currentTime);
        actions.update(.25f);
        action.isFinished = true;
        actions.updateRender(1f);
        assertEquals(1, actions.size());
        assertEquals(.25f, actions.currentTime);
        actions.update(.25f);
        actions.clear();
        assertEquals(1, action.starts);
        assertEquals(1, action.ends);
    }

    @Test
    void cancellationBeforeFirstTickEndsWithoutStarting() {
        Probe action = new Probe();
        actions.addToEnd(action);
        actions.clear();
        assertEquals(0, action.starts);
        assertEquals(1, action.ends);
        assertNull(action.parent);
    }

    @Test
    void removingTheNextActionDuringUpdateStillVisitsItsSuccessor() {
        Probe cancelled = new Probe();
        Probe survivor = new Probe();
        actions.addToEnd(new BlankAction() {
            public void update(float dt) { actions.remove(Probe.class); }
        });
        actions.addToEnd(cancelled);
        actions.addToEnd(survivor);
        actions.update(.25f);
        assertEquals(1, cancelled.ends);
        assertEquals(0, cancelled.starts);
        assertEquals(1, survivor.updates);
    }

    @Test
    void cancellingPlacementBeforeItsFirstTickReleasesTheLimb() {
        actions.inserted(new Entity());
        Race race = new Race();
        actions.e.add(race);
        APlaceBackHand place = new APlaceBackHand();
        place.reserve(race, Race.LIMB_BACK_HAND);
        actions.addToEnd(place);
        assertEquals(1, race.limbTotals[Race.LIMB_BACK_HAND]);
        actions.clear();
        assertEquals(0, race.limbTotals[Race.LIMB_BACK_HAND]);
    }

    @Test
    void clearAlsoEndsSuccessorsAddedByCleanup() {
        Probe successor = new Probe();
        Probe first = new Probe() {
            public void onEnd() {
                super.onEnd();
                addAfterMe(successor);
            }
        };
        actions.addToEnd(first);
        actions.clear();
        assertEquals(0, actions.size());
        assertEquals(1, first.ends);
        assertEquals(0, successor.starts);
        assertEquals(1, successor.ends);
    }

    @Test
    void resetClearsFlagsLinksAndStartState() {
        Probe action = new Probe();
        actions.addToEnd(action);
        actions.update(.25f);
        actions.clear();
        action.isBlocking = action.isFinished = action.wasBlocked = true;
        action.lanes = Action.LANE_BUILD;
        action.parent = actions;
        action.setNext(action);
        action.setPrev(action);
        action.reset();
        assertFalse(action.isBlocking || action.isFinished || action.wasBlocked);
        assertEquals(0, action.lanes);
        assertNull(action.parent);
        assertNull(action.getNext());
        assertNull(action.getPrev());
        actions.addToEnd(action);
        actions.update(.25f);
        assertEquals(2, action.starts);
    }

    private static class Probe extends BlankAction {
        int starts;
        @Override
        public void onStart() { starts++; }

        int updates;
        int ends;

        @Override
        public void update(float dt) {
            updates++;
        }

        @Override
        public void onEnd() {
            ends++;
        }
    }
}
