package com.niz.world;

import com.niz.game.entity.EntityFactory;

import com.badlogic.gdx.files.FileHandle;

public class WorldDefinition {

	public String name;
	public int seed;
	transient public FileHandle folder;
	public boolean[] unlockedStartingCharacters = new boolean[EntityFactory.CHAR_SELECT_CHARACTERS];

	public boolean isRoomEditor = false;

	public int totalLevels = 3;
	public String[] bigRooms = {"easybig", "medbig", "hardbig"}
	, smallRooms = {"easy", "med", "hard"}
	, startRooms = {"easystart", "medstart", "hardstart"}
	, endRooms = {"easyend", "medend", "hardend"};

	public WorldDefinition(){
		unlockedStartingCharacters[0] = true;
	}
	
	
	public void set(int seed, String worldName){
		this.seed = seed;
		name = worldName;
	}

}
