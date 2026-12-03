package com.niz.system;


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
import com.niz.Data;
import com.niz.WorldDefinition;
import com.niz.actions.mapgen.ALoadEntities;
import com.niz.actions.mapgen.ASaveEntities;
import com.niz.component.Inventory;
import com.niz.component.Player;
import com.niz.item.Item;
import com.niz.component.Belt;

public class EntitySerializationSystem extends EntitySystem {

	ComponentMapper<Inventory> invM = ComponentMapper.getFor(Inventory.class);

	private EngineNiz engine;
	private ImmutableArray<Entity> entities;
	public WorldDefinition worldDef;

	@Override
	public void addedToEngine(Engine engine) {
		this.engine = (EngineNiz) engine;
		Family family = Family.one(Player.class).get();
		entities = engine.getEntitiesFor(family);
	}

	public void saveAllNow() {
		if (worldDef == null || entities.size() == 0) return;
		FileHandle file = worldDef.folder.child("player.e");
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

	public void loadGame(Array<PooledEntity> players) {
		players.clear();
		Kryo kryo = Data.kryoPool.borrow();
		try (Input input = new Input(worldDef.folder.child("player.e").read())) {
			int size = input.readInt();
			for (int i = 0; i < size; i++) {
				PooledEntity player = ALoadEntities.readEntity(input, kryo, engine);
				players.add(player);
				engine.setNextEntityId(Math.max(engine.getNextEntityId(), player.getId() + 1));
				Inventory inv = invM.get(player);
				inv.dirty = inv.dirtyLimbs = true;
			}
			if (size > 0 && players.peek().getComponent(Belt.class) == null) {
				// Old saves appended a single HUD belt after the last player.
				for (PooledEntity p : players) p.add(Belt.class);
				readLegacyBelt(input, players.peek());
			} else if (!input.eof()) {
				int level = input.readInt();
				OverworldSystem world = engine.getSystem(OverworldSystem.class);
				if (world != null) world.currentZ = level;
			}
		} finally {
			Data.kryoPool.release(kryo);
		}
	}

	private void readLegacyBelt(Input input, PooledEntity player) {
		Belt belt = player.getComponent(Belt.class);
		Inventory inv = invM.get(player);
		int size = input.readInt();
		for (int i = 0; i < size; i++) {
			int hash = input.readInt();
			int doing = input.readInt();
			Item item = inv.getItem(hash);
			if (i >= Belt.SLOTS || item == null) continue;
			belt.hashes[i] = hash;
			if (doing < 0 || doing >= item.getDef().doings.size) continue;
			belt.doings[i] = doing;
			int limb = item.getDef().doings.get(doing).limbIndex;
			if (inv.getPrimaryItemKey(limb) == hash) {
				inv.setActiveItem(hash, doing);
				belt.activeSlot = i;
			}
		}
	}
}
