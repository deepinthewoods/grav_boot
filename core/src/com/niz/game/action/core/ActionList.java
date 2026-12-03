package com.niz.game.action.core;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.KryoSerializable;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
import com.niz.util.DoublyLinkedList;


public class ActionList implements Component, Poolable, KryoSerializable{
	

	private static final String TAG = "action list";
	//public DoublyLinkedList actions;
	public transient Entity e;
	//public transient World world;
	public DoublyLinkedList actions;// = new DoublyLinkedList<Action>();;
	public int lanes;
	public ActionList(){
		
		actions = new DoublyLinkedList();
    }
	
    // The next original node to visit. Callbacks can remove it or insert successors.
    private transient Action nextUpdate;

    public void update(float dt) {
        currentTime += dt;
        lanes = 0;
        if (actions.isEmpty()) return;
        nextUpdate = actions.getFirst();
        try {
            while (nextUpdate.getNext() != null) {
                Action action = nextUpdate;
                nextUpdate = action.getNext();
                if ((lanes & action.lanes) != 0) continue;
                if (action.first) {
                    action.first = false;
                    action.onStart();
                    if (action.parent != this) continue;
                }
                action.update(dt);
                if (action.parent != this) continue;
                if (action.isBlocking) lanes |= action.lanes;
                if (action.isFinished) end(action);
            }
        } finally {
            nextUpdate = null;
        }
    }

    private void end(Action action) {
        if (action.ending) return;
        action.ending = true;
        try {
            action.onEnd();
        } finally {
            if (nextUpdate == action) nextUpdate = action.next;
            actions.remove(action);
            action.parent = null;
            action.ending = false;
        }
    }
@Override
public String toString() {
	String s = "";
	if (actions.isEmpty()) return "";
	Action action = actions.getFirst();
	while (action.getNext() != null){
		Action next = action.getNext();
		
		s += action.getClass().getSimpleName() + " ";
		action = next;
		
	}
    return s;
}
    @Override
    public void reset() {
        clear();
        e = null;
        engine = null;
        lanes = 0;
        currentTime = 0;
    	
    }

    public void addToStart(Action a){
        actions.addFirst(a);
        
        a.parent = this;

        //a.onStart();
    }
    public void addToEnd(Action a){
    	actions.addLast(a);
        a.parent = this;

        
        //a.onStart();

    }
   
    protected void addBefore(Action a, Action toAdd){
    	
        //a.addBeforeMe(toAdd);
    	actions.addBefore(a, toAdd);
        toAdd.parent = this;
        //toAdd.onStart();

    }
    protected void addAfter(Action a, Action toAdd){
        //a.addAfterMe(toAdd);
    	actions.addAfter(a, toAdd);
        toAdd.parent = this;
        //toAdd.onStart();
    }


    public float currentTime;

	public EngineNiz engine;


    public void inserted(Entity e) {
	    this.e = e;
	    //Array.ArrayIterator<Action> iter = actions.iter();
	    if (actions.isEmpty()) return;
	    Action a = actions.getFirst();
	    while (a.getNext() != null){
	        
	        a.parent = this;
	        //a.onStart();
	        a = a.getNext();
	    }
	    ///Gdx.app.log(TAG, "inserted!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!");
	}

    public boolean containsAction(Class<? extends Action> clas) {
        return getAction(clas) != null;
    }

    public <T extends Action> T getAction(Class<T> clas) {
        return actions.get(clas);
    }

    public void remove(Class<? extends Action> clas) {
        Action action = getAction(clas);
        if (action != null) end(action);
    }

    public void addToStart(Class<? extends Action> clas) {
        addToStart(Action.create(clas));
    }

    public void clear() {
        while (!actions.isEmpty()) {
            Action action = actions.getFirst();
            while (action.ending) action = action.next;
            if (action.next == null) break;
            end(action);
        }
    }

    public int size() {
        return actions.size();
    }

	@Override
	public void write(Kryo kryo, Output output) {
		output.writeInt(lanes);
		output.writeInt(actions.size());
		if (actions.isEmpty()) return;
		Action action = actions.getFirst();
		while (action.getNext() != null){
			//Gdx.app.log(TAG, "writing "+action.getClass());
			kryo.writeClassAndObject(output, action);
			action = action.getNext();
		}
	}

	@Override
	public void read(Kryo kryo, Input input) {
		clear();
		lanes = input.readInt();
		int total = input.readInt();
		for (int i = 0; i < total; i++){
			Action action = (Action) kryo.readClassAndObject(input);
			this.addToEnd(action);
		}
	}

    public void updateRender(float dt) {
        if (actions.isEmpty()) return;
        int blocked = 0;
        for (Action action = actions.getFirst(); action.next != null; action = action.next) {
            if (action.first || (blocked & action.lanes) != 0) continue;
            action.updateRender(dt);
            if (action.isBlocking) blocked |= action.lanes;
        }
    }
}
