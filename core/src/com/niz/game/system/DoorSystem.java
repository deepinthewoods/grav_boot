package com.niz.game.system;

import com.niz.world.map.Arrival;
import com.niz.world.map.OverworldSystem;
import com.niz.world.map.Space;

import com.niz.game.GameEngine;
import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntityListener;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.LongArray;
import com.badlogic.gdx.utils.LongMap;
import com.niz.game.component.Body;
import com.niz.game.component.Door;
import com.niz.game.component.OnDoor;
import com.niz.game.component.Physics;
import com.niz.game.component.Player;
import com.niz.game.component.Position;
import com.niz.game.events.DoorsAvailable;

public class DoorSystem extends EntitySystem implements EntityListener {
	private final Family players = Family.all(Position.class, Body.class, Player.class).get();
	private final LongMap<DoorsAvailable> published = new LongMap<>();
	private static final LongArray EMPTY = new LongArray(0);
	private ImmutableArray<Entity> doorEntities;
	private ImmutableArray<Entity> playerEntities;
	private BucketSystem buckets;
	private GameEngine engine;
	private final ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);
	private final ComponentMapper<Body> bodyM = ComponentMapper.getFor(Body.class);
	private final ComponentMapper<OnDoor> onDoorM = ComponentMapper.getFor(OnDoor.class);

	@Override
	public void addedToEngine(Engine engine) {
		this.engine = (GameEngine) engine;
		playerEntities = engine.getEntitiesFor(players);
		doorEntities = engine.getEntitiesFor(Family.all(Door.class, Position.class, Body.class).get());
		buckets = engine.getSystem(BucketSystem.class);
		engine.addEntityListener(Family.all(Player.class, Body.class, Position.class, OnDoor.class).get(), this);
	}

	@Override
	public void removedFromEngine(Engine engine) {
		engine.removeEntityListener(this);
		for (Entity player : playerEntities) clearAvailability(player.getId());
	}

	@Override
	public void entityAdded(Entity entity) {}

	@Override
	public void entityRemoved(Entity entity) {
		clearAvailability(entity.getId());
	}

	private void clearAvailability(long playerId) {
		if (published.remove(playerId) != null)
			engine.events.doorsAvailable.dispatch(new DoorsAvailable(playerId, EMPTY));
	}

	/** Applies a queued choice only while the player still has that contact. */
	public void useDoor(long playerId, long doorId) {
		Entity player = engine.getEntity(playerId);
		Entity door = engine.getEntity(doorId);
		if (player == null || !players.matches(player) || door == null) return;
		OnDoor contact = onDoorM.get(player);
		Door destination = door.getComponent(Door.class);
		if (contact == null || !contact.doors.contains(doorId) || destination == null) return;

		if (destination.kind == Door.Kind.TELEPORT) {
			posM.get(player).pos.set(destination.endPoint.x + .5f, destination.endPoint.y + 1);
			player.getComponent(Physics.class).onGround = false;
		} else {
			travel(destination, posM.get(door).pos);
		}
		player.remove(OnDoor.class);
	}

	/** Takes the players through a door that leaves the level or the space. */
	private void travel(Door door, Vector2 doorPos) {
		// No overworld (headless setups without one): nothing to travel in.
		OverworldSystem world = engine.getSystem(OverworldSystem.class);
		if (world == null) return;
		switch (door.kind) {
		case ENTER_DUNGEON:
			world.setSurfaceReturn(doorPos.x, doorPos.y);
			world.travel(Space.dungeon(door.dungeonId, door.level), Arrival.index(Arrival.TOP));
			break;
		case LEVEL_DOWN:
			world.travel(Space.dungeon(door.dungeonId, door.level), Arrival.index(Arrival.TOP));
			break;
		case LEVEL_UP:
			world.travel(Space.dungeon(door.dungeonId, door.level), Arrival.index(Arrival.BOTTOM));
			break;
		case TO_SURFACE:
			world.travel(Space.surface(), world.surfaceReturnArrival());
			break;
		default:
			break;
		}
	}

	@Override
	public void update(float deltaTime) {
		for (Entity player : playerEntities) {
			OnDoor previous = onDoorM.get(player);
			if (previous != null) previous.doors.clear();
		}
		for (Entity door : doorEntities) {
			Vector2 pos = posM.get(door).pos;
			Body body = bodyM.get(door);
			for (LongArray bucket : buckets.getSmallBucketsAround(pos.x, pos.y)) {
				for (int j = 0; j < bucket.size; j++) {
					Entity player = engine.getEntity(bucket.get(j));
					if (player == null || !players.matches(player)) continue;
					Vector2 playerPos = posM.get(player).pos;
					Body playerBody = bodyM.get(player);
					if (Math.abs(playerPos.x - pos.x) < playerBody.width
							&& Math.abs(playerPos.y - pos.y) < playerBody.height + body.height) {
						OnDoor contact = onDoorM.get(player);
						if (contact == null) {
							contact = engine.createComponent(OnDoor.class);
							player.add(contact);
						}
						if (!contact.doors.contains(door.getId())) contact.doors.add(door.getId());
					}
				}
			}
		}
		for (Entity player : playerEntities) {
			OnDoor contact = onDoorM.get(player);
			if (contact == null) continue;
			long id = player.getId();
			if (contact.doors.size == 0) {
				player.remove(OnDoor.class);
				continue;
			}
			DoorsAvailable previous = published.get(id);
			if (previous == null || !previous.matches(contact.doors)) {
				DoorsAvailable choices = new DoorsAvailable(id, contact.doors);
				published.put(id, choices);
				engine.events.doorsAvailable.dispatch(choices);
			}
			if (contact.doors.size == 1) engine.commands.useDoor(id, contact.doors.first());
		}
	}
}
