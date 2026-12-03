package com.niz.world.persistence;

import com.niz.world.map.OverworldSystem;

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
			for (Entity e : entities) ASaveEntities.writeEntity((PooledEntity)e, output, kryo);
			OverworldSystem world = engine.getSystem(OverworldSystem.class);
			output.writeInt(world == null ? 0 : world.currentZ);
		} finally {
			Data.kryoPool.release(kryo);
		}
		temp.moveTo(file);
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
			int level = input.readInt();
			OverworldSystem world = engine.getSystem(OverworldSystem.class);
			if (world != null) world.currentZ = level;
		} finally {
			Data.kryoPool.release(kryo);
		}
	}
}
