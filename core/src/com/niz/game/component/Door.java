package com.niz.game.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.utils.Pool;

public class Door implements Component, Pool.Poolable {
/** What using the door does. */
public enum Kind {
	/** Moves the user to {@link #endPoint} in the same level. */
	TELEPORT,
	/** Surface to {@code DUNGEON(dungeonId, level)}, arriving at that level's top arrival point. */
	ENTER_DUNGEON,
	/** Level z to {@code DUNGEON(dungeonId, level)} with {@code level = z + 1}, arriving at the top arrival point. */
	LEVEL_DOWN,
	/** Level z to {@code DUNGEON(dungeonId, level)} with {@code level = z - 1}, arriving at the bottom arrival point. */
	LEVEL_UP,
	/** Dungeon level 0 to the surface, arriving at the stored surface return position. */
	TO_SURFACE
}

public Kind kind = Kind.TELEPORT;
/** Target dungeon id of {@link Kind#ENTER_DUNGEON}, {@link Kind#LEVEL_DOWN} and {@link Kind#LEVEL_UP}. */
public int dungeonId;
/** Target dungeon level of the same kinds. */
public int level;
/** Destination of {@link Kind#TELEPORT}. */
public GridPoint2 endPoint = new GridPoint2();

public Door(){
    reset();
}

@Override
public void reset(){
		kind = Kind.TELEPORT;
		dungeonId = 0;
		level = 0;
		endPoint.set(0, 0);
	}
}
