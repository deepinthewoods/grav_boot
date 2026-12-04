package com.niz.world.persistence;

import com.niz.world.map.OverworldSystem;
import com.niz.world.map.Space;

import com.niz.game.entity.EntityRestorer;


import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
import com.niz.util.Data;
import com.niz.game.component.Inventory;
import com.niz.game.component.Player;

public class EntitySerializationSystem extends EntitySystem {

	ComponentMapper<Inventory> invM = ComponentMapper.getFor(Inventory.class);

	private EngineNiz engine;
	private ImmutableArray<Entity> entities;

	@Override
	public void addedToEngine(Engine engine) {
		this.engine = (EngineNiz) engine;
		Family family = Family.one(Player.class).get();
		entities = engine.getEntitiesFor(family);
	}

	public void saveAllNow(FileHandle folder) {
		if (entities.size() == 0) return;
		FileHandle file = folder.child("player.e");
		Kryo kryo = Data.kryoPool.borrow();
		FileHandle temp = file.sibling("player.e.tmp");
		try (Output output = new Output(temp.write(false))) {
			output.writeInt(entities.size());
			for (Entity e : entities) ChunkIO.writeEntity((PooledEntity)e, output, kryo);
			writeLocation(output, engine.getSystem(OverworldSystem.class));
		} finally {
			Data.kryoPool.release(kryo);
		}
		temp.moveTo(file);
	}

	/**
	 * The location after the players: space kind, dungeon id, level, surface return x and y (NaN when the players never
	 * entered a dungeon from the surface). The menu space is never a saved location; it saves as dungeon 0, level 0.
	 */
	private static void writeLocation(Output output, OverworldSystem world) {
		Space space = world == null ? Space.dungeon(0, 0) : world.space();
		if (space.kind == Space.Kind.MENU) space = Space.dungeon(0, 0);
		boolean hasReturn = world != null && world.hasSurfaceReturn();
		output.writeInt(space.kind.ordinal());
		output.writeInt(space.dungeonId);
		output.writeInt(space.level);
		output.writeFloat(hasReturn ? world.surfaceReturnX() : Float.NaN);
		output.writeFloat(hasReturn ? world.surfaceReturnY() : Float.NaN);
	}

	private static void readLocation(Input input, OverworldSystem world) {
		int kind = input.readInt(), dungeonId = input.readInt(), level = input.readInt();
		float returnX = input.readFloat(), returnY = input.readFloat();
		if (world == null) return;
		Space.Kind[] kinds = Space.Kind.values();
		Space space = Space.of(kind >= 0 && kind < kinds.length ? kinds[kind] : Space.Kind.DUNGEON, dungeonId, level);
		world.restoreSpace(space, !Float.isNaN(returnX), returnX, returnY);
	}

	public void loadGame(FileHandle folder, Array<PooledEntity> players) {
		players.clear();
		Kryo kryo = Data.kryoPool.borrow();
		try (Input input = new Input(folder.child("player.e").read())) {
			int size = input.readInt();
			for (int i = 0; i < size; i++) {
				PooledEntity player = EntityRestorer.read(input, kryo, engine);
				players.add(player);
				Inventory inv = invM.get(player);
				inv.dirty = inv.dirtyLimbs = true;
			}
			readLocation(input, engine.getSystem(OverworldSystem.class));
		} finally {
			Data.kryoPool.release(kryo);
		}
	}
}
