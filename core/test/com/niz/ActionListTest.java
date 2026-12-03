package com.niz;

import com.niz.game.action.core.Action;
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
    void currentBehaviour_removeAndClearSkipOnEnd() {
        Probe removed = new Probe();
        Probe cleared = new Probe();
        actions.addToEnd(removed);
        actions.addToEnd(cleared);
        actions.update(.25f);
        actions.remove(Probe.class);
        actions.clear();
        assertEquals(0, actions.size());
        assertEquals(0, removed.ends);
        assertEquals(0, cleared.ends);
    }

    private static class Probe extends BlankAction {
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
