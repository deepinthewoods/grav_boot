package com.niz.game.component;

import com.niz.game.item.ItemDefinitions;

import java.util.Arrays;

import java.util.Iterator;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.badlogic.gdx.utils.IntMap;
import com.badlogic.gdx.utils.IntMap.Entry;
import com.badlogic.gdx.utils.IntMap.Values;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.badlogic.gdx.utils.Pools;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.KryoSerializable;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
import com.niz.game.item.Doing;
import com.niz.game.item.Item;
import com.niz.game.item.ItemDef;
import com.niz.game.item.ItemModifier;


public class Inventory implements Component, Poolable, KryoSerializable{
	private static final String TAG = "inv";
	public IntMap<Item> items = new IntMap<Item>();
	private int[] primaryItem = new int[Race.TOTAL_BODY_PARTS],
	primaryDoing = new int[Race.TOTAL_BODY_PARTS];
	
	public boolean dirty;
	public int activeLimb;
	public boolean dirtyLimbs;
	public static int nextHash = 10;


	@Override
	public void write(Kryo kryo, Output output) {
		output.writeInt(primaryItem.length);
		output.writeInt(activeLimb);
		for (int doing : primaryDoing) output.writeInt(doing);
		for (int i = 0; i < primaryItem.length; i++){
			output.writeInt(primaryItem[i]);
		}
		output.writeInt(items.size);
		Iterator<Entry<Item>> i = items.iterator();
		while (i.hasNext()){
			Entry<Item> entry = i.next();
			Item it = entry.value;
			output.writeInt(entry.key);
			
			output.writeInt(it.id);
			output.writeInt(it.count);
			output.writeFloat(it.durability);			
			
			output.writeInt(it.modifiers.size);
			for (int c = 0; c < it.modifiers.size; c++){
				kryo.writeClassAndObject(output, it.modifiers.get(c));
			}
			
			
		}
	}

	@Override
	public void read(Kryo kryo, Input input) {
		int primaryItemsLength = input.readInt();
		activeLimb = input.readInt();
		primaryDoing = new int[primaryItemsLength];
		for (int i = 0; i < primaryItemsLength; i++) primaryDoing[i] = input.readInt();
		if (primaryItem.length != primaryItemsLength){
			primaryItem = new int[primaryItemsLength];
		}
		for (int primaryI = 0; primaryI  < primaryItemsLength; primaryI++){
			primaryItem[primaryI] = input.readInt();
		}
		int itemsLength = input.readInt();
		for (int itemIndex = 0; itemIndex < itemsLength; itemIndex++){
			Item i = Pools.obtain(Item.class);
			int key = input.readInt();
			i.set(input.readInt(), input.readInt(), input.readFloat());
			i.hash = key;
			int modTotal = input.readInt();
			for (int modCount = 0; modCount < modTotal; modCount++){
				i.modifiers.add((ItemModifier) kryo.readClassAndObject(input));
			}
			items.put(key, i);
			nextHash = Math.max(nextHash, key + 1);
			dirty = true;
		}
	}
	
	// Takes ownership of a detached item: keep it in inventory or return it to Pools once stacked.
	public void addItem(Item item){
		//Gdx.app.log(TAG, "add item"+item.id);
		dirty = true;
		if (item.count < 0) throw new GdxRuntimeException("item amount cannont be < 0");
		if (item.modifiers.size > 0){
			items.put(item.hash, item);
			//Gdx.app.log(TAG, "add item with modifiers");
			return;
		}
		Iterator<Entry<Item>> i = items.iterator();
		while (i.hasNext()){
			Entry<Item> ent = i.next();
			Item val = ent.value;
			if (val.stack(item)){
				Pools.free(item);
				return;
			}
			//if (val.id == item.id){
				//val.count += item.count;
				//Pools.free(item);
				//Gdx.app.log(TAG, "add item added to stack");
				//return;
			//}
		}
		items.put(item.hash, item);;
		//Gdx.app.log(TAG, "add item");
	}
	public void update() {
		Iterator<Entry<Item>> i = items.iterator();
		while (i.hasNext()){
			Entry<Item> ent = i.next();
			Item val = ent.value;
			//Gdx.app.log(TAG, "item "+val.getDef().name+val.count);
			if (val.count <= 0) {
				//Gdx.app.log(TAG, "remove item");
				i.remove();
				Pools.free(val);
				continue;
			}
			if (val.durability < 0f){
				i.remove();
				Pools.free(val);
				continue;
			}
			
			
		}
		
	}
	public Item getActiveItem(int limb) {
		//if (items.size <= primaryItem) return ItemDefinitions.defaultItem;
		Item i = items.get(primaryItem[limb]);
		if (i == null) return ItemDefinitions.defaultItem;//throw new GdxRuntimeException("null "+items);;
		return i;
	}
	
	public void setActiveItem(int itemHash, int doingIndex){
		Item item = this.getItem(itemHash);
		if (item == null) item = ItemDefinitions.defaultItem;
		ItemDef def = item.getDef();
		
		if (doingIndex < def.doings.size){
			
			int limb = def.doings.get(doingIndex).limbIndex;
			for (int i = 0; i < primaryItem.length; i++){
				if (primaryItem[i] == itemHash){
					primaryItem[i] = 0;
					primaryDoing[i] = 0;
					//Gdx.app.log(TAG, "change active item DUPOEDUPEDUPEDUPDUPDUPDUDP "+i);;
					
				}
			}
			primaryItem[limb] = itemHash;
			primaryDoing[limb] = doingIndex;
			activeLimb = limb;
			//Gdx.app.log(TAG, "change active item"+primaryItem[limb]);;
		}
		//if (itemHash == 0) throw new GdxRuntimeException("null "+primaryItem);;
	}

	public void addItem(ItemDef itemDef, int i) {
		//Gdx.app.log(TAG, "not null"+items);;

		Item item = Pools.obtain(Item.class);
		
		item.count = i;
		item.id = itemDef.id;
		item.hash = nextHash();
		addItem(item);
		//Gdx.app.log(TAG, "added"+items);;

	}

	@Override
	public void reset() {
		for (Item item : items.values()) Pools.free(item);
		items.clear();
		Arrays.fill(primaryItem, 0);
		Arrays.fill(primaryDoing, 0);
		activeLimb = 0;
		dirty = dirtyLimbs = false;
	}

	public Item getItem(int hash) {
		return items.get(hash);
	}

	public Doing getActiveDoing(int limb) {
		//Gdx.app.log(TAG, "active doing"+primaryDoing + "  "+primaryItem +
		//		"  "+ getActiveItem().getDef().doings.size);
		Item item = getActiveItem(limb);
		return item.getDef().doings.get(item == ItemDefinitions.defaultItem ? 0 : primaryDoing[limb]);
	}


	public int getItemIDByLimb(int limb) {
		
		Item item = getItem(primaryItem[limb]);
		if (item == null) return 0;
		int id = item.getDef().id;
		//Gdx.app.log(TAG,  "idIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIDIIDIDIDIDIIDIDIIDIDIIDI "+id);
		//id = 1;
		return id;
	}

	public void addItem(int itemID, int i) {
		addItem(ItemDefinitions.defs.get(itemID), i);
	}

	public static int nextHash() {
		
		return nextHash++;
		
	}

	public void copyFrom(Inventory inventory) {
		Values<Item> re = inventory.items.values();
		
		while (re.hasNext){
			Item item = re.next();
			addItem(item.getDef(), item.count);
		}
		
	}

	/**
	 *
	 */
	public void equipAll(Entity e) {
		Race race = e.getComponent(Race.class);
		for (Entry<Item> ent : items.entries()){
			for (int i = 0; i < ent.value.getDef().doings.size; i++){
				Doing d = ent.value.getDef().doings.get(i);
				if (getActiveItem(d.limbIndex) == ItemDefinitions.defaultItem && race.enabledLimb[d.limbIndex]){
					this.setActiveItem(ent.key, i);

				}
			}
		}
		dirtyLimbs = true;
	}


}


