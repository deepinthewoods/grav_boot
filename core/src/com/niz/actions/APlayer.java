package com.niz.actions;

import com.niz.observer.SubjectKeys;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.gdx.utils.LongArray;
import com.niz.action.Action;
import com.niz.component.OnDoor;
import com.niz.observer.Subject;
import com.niz.observer.Subject.Event;

public class APlayer extends Action {

	private Subject subject;
	private final transient LongArray previousDoors = new LongArray();
	static ComponentMapper<OnDoor>onDoorM = ComponentMapper.getFor(OnDoor.class);

	@Override
	public void update(float dt) {
		
	}
	@Override
	public void updateRender(float dt) {
		OnDoor door = onDoorM.get(parent.e);
		if (door == null || door.doors.size == 0) {
			clearDoors();
		} else if (!previousDoors.equals(door.doors)) {
			previousDoors.clear();
			previousDoors.addAll(door.doors);
			subject.notify(parent.e, Event.ON_DOOR, door);
		}
	}
	@Override
	public void onEnd() {
		clearDoors();
		subject = null;
	}

	private void clearDoors() {
		if (previousDoors.size == 0) return;
		previousDoors.clear();
		subject.notify(parent.e, Event.ON_DOOR, null);
	}

	@Override
	public void onStart() {
		subject = parent.engine.getSubject(SubjectKeys.SCREEN);
	}

}
