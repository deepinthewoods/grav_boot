package com.niz.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.math.GridPoint2;

public class RoomDefinition implements Component {
public static final String FILE_NAME = "room.json";
public GridPoint2 min9 = new GridPoint2(), max9 = new GridPoint2(), 
min = new GridPoint2(), max = new GridPoint2();
}
