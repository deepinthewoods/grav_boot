package com.niz.game.system;

import com.niz.world.map.OverworldSystem;

import com.niz.game.GameEngine;
import com.niz.game.entity.EntityFactory;

import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.niz.game.FrameSystem;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.math.Vector2;
import com.niz.game.component.DragBlock;
import com.badlogic.gdx.math.GridPoint2;
import com.niz.game.events.RoomDefinitionChanged;
import com.niz.game.component.Position;
import com.niz.game.component.RoomDefinition;

public class RoomSystem extends FrameSystem {

	private static final String TAG = "Room System";
	private ImmutableArray<Entity> entities;
	private RoomDefinition previousDefinition;
	private RoomDefinitionChanged previous;
	private GameEngine engine;
	private int requestedCorner = -1;
	private long handleId = -1;

	@Override
	public void addedToEngine(Engine engine) {
		entities = engine.getEntitiesFor(Family.all(RoomDefinition.class).get());

		this.engine = ((GameEngine)engine);
	}

	@Override
	public void update(float deltaTime) {
		Entity handle = engine.getEntity(handleId);
		if (requestedCorner < 0 || entities.size() == 0) {
			if (handle != null) engine.removeEntity(handle);
			handleId = -1;
			handle = null;
		}
		if (entities.size() == 0) {
			requestedCorner = -1;
			previousDefinition = null;
			previous = null;
			return;
		}
		
		Entity room = entities.get(0); // Editor commands target the first room.
		RoomDefinition def = room.getComponent(RoomDefinition.class);
		if (requestedCorner >= 0 && (handle == null || handle.getComponent(DragBlock.class).type != requestedCorner)) {
			GridPoint2 corner = switch (requestedCorner) {
				case DragBlock.MIN -> def.min;
				case DragBlock.MAX -> def.max;
				case DragBlock.MIN9 -> def.min9;
				default -> def.max9;
			};
			if (handle == null) {
				handleId = EntityFactory.spawnDragHandle(engine, requestedCorner, corner);
				normalizeBounds(def);
			} else {
				handle.getComponent(DragBlock.class).type = requestedCorner;
				handle.getComponent(Position.class).pos.set(corner.x, corner.y);
			}
		}
		copyDraggedCorner(def, handle);
		publishChanges(room, def);
	}

	private void copyDraggedCorner(RoomDefinition def, Entity handle) {

		if (handle != null) {
			Vector2 p = handle.getComponent(Position.class).pos;
			DragBlock drag = handle.getComponent(DragBlock.class);
			switch (drag.type){
			case DragBlock.MIN:def.min.set((int)p.x, (int)p.y);
			break;case DragBlock.MAX:def.max.set((int)p.x, (int)p.y);
			break;case DragBlock.MIN9:def.min9.set((int)p.x, (int)p.y);
			break;case DragBlock.MAX9:def.max9.set((int)p.x, (int)p.y);
			}
			normalizeBounds(def);
		}
	}

	private void normalizeBounds(RoomDefinition def) {
		if (def.min.x > def.max.x){
			int t = def.min.x;
			def.min.x = def.max.x;
			def.max.x = t;
		}
		if (def.min.y > def.max.y){
			int t = def.min.y;
			def.min.y = def.max.y;
			def.max.y = t;
		}
		if (def.min9.x > def.max9.x){
			int t = def.min9.x;
			def.min9.x = def.max9.x;
			def.max9.x = t;
		}
		if (def.min9.y > def.max9.y){
			int t = def.min9.y;
			def.min9.y = def.max9.y;
			def.max9.y = t;
		}
	}

	private void publishChanges(Entity room, RoomDefinition def) {
		if (previousDefinition == def && previous.roomId() == room.getId()
				&& previous.minX() == def.min.x && previous.minY() == def.min.y
				&& previous.maxX() == def.max.x && previous.maxY() == def.max.y
				&& previous.patchMinX() == def.min9.x && previous.patchMinY() == def.min9.y
				&& previous.patchMaxX() == def.max9.x && previous.patchMaxY() == def.max9.y) return;
		previousDefinition = def;
		previous = new RoomDefinitionChanged(room.getId(), def.min.x, def.min.y, def.max.x, def.max.y,
				def.min9.x, def.min9.y, def.max9.x, def.max9.y);
		engine.events.roomDefinitionChanged.dispatch(previous);
	}

	public void editCorner(boolean patch, boolean maximum) {
		if (entities.size() == 0) return;
		commitHandle();
		requestedCorner = patch ? (maximum ? DragBlock.MAX9 : DragBlock.MIN9) : (maximum ? DragBlock.MAX : DragBlock.MIN);
		engine.events.roomEditActive.dispatch(true);
	}

	private void commitHandle() {
		if (entities.size() == 0 || requestedCorner < 0) return;
		Entity room = entities.get(0);
		RoomDefinition def = room.getComponent(RoomDefinition.class);
		Entity handle = engine.getEntity(handleId);
		if (handle != null && handle.getComponent(DragBlock.class).type == requestedCorner) {
			copyDraggedCorner(def, handle);
			publishChanges(room, def);
		}
	}

	public void finishEdit() {
		if (requestedCorner < 0) return;
		commitHandle();
		requestedCorner = -1;
		engine.events.roomEditActive.dispatch(false);
	}

	public void saveRoom() {
		if (entities.size() == 0) return;
		commitHandle();
		RoomDefinition def = entities.get(0).getComponent(RoomDefinition.class);
		RoomCatalogSystem.writeRoomFile(engine.getSystem(OverworldSystem.class).definition().folder.child(RoomDefinition.FILE_NAME), def);
	}
}
