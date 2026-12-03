package com.niz.game.action.core;

import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.reflect.ClassReflection;
import com.badlogic.gdx.utils.reflect.ReflectionException;



/**
 * onStart runs once, immediately before the first unblocked update. onEnd runs exactly once
 * when the action finishes or is removed, including cancellation before that update.
 * The action is still linked during onEnd so it can schedule a successor.
 */
public abstract class Action {
	public static final int LANE_BUILD = 2, LANE_BACK_ARM = 4, LANE_FRONT_ARM = 8, LANE_TAIL = 16
			, LANE_NECK = 32;
	public static final int LANE_PATH = 64;
	
	
    public boolean isBlocking, isFinished;
    public int lanes;
    public transient ActionList parent;
    public boolean wasBlocked;
    public transient Action next; // Pointers to next and previous nodes
	protected transient Action prev;
	boolean first = true;
    
    transient boolean ending;

    protected final boolean hasStarted() { return !first; }

    /** For data-selected action types. Statically known actions use their constructors. */
    public static <T extends Action> T create(Class<T> type) {
        try {
            return ClassReflection.newInstance(type);
        } catch (ReflectionException ex) {
            throw new GdxRuntimeException("Cannot create action " + type.getName(), ex);
        }
    }


    public abstract void update(float dt);

    public abstract void onEnd();

    public abstract void onStart();

    public Action addBeforeMe(Action a){
        parent.addBefore(this, a);
        return a;
    }
    public Action addAfterMe(Action a){
        parent.addAfter(this, a);
        return a;
    }
    
    public void addAfterMe(Class<? extends Action> type) {
        addAfterMe(create(type));
    }

    public void addBeforeMe(Class<? extends Action> type) {
        addBeforeMe(create(type));
    }

    /** Returns the previous node of this node */
    public Action getPrev() { return prev; }
    /** Returns the next node of this node */
    public Action getNext() { return next; }
    
    /** Sets the previous node of this node */
    public void setPrev(Action newPrev) { prev = newPrev; }
    /** Sets the next node of this node */
    public void setNext(Action newNext) { next = newNext; }


    public void reset() {
        isBlocking = isFinished = wasBlocked = ending = false;
        lanes = 0;
        parent = null;
        prev = next = null;
        first = true;
    }

    /** Presentation only. Called for actions already started by a fixed tick. */
    public void updateRender(float dt) {}
}
