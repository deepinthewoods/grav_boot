package com.niz.world.mapgen;

import java.util.ArrayList;
import java.util.List;

import com.badlogic.ashley.core.EngineNiz;
import com.niz.game.entity.EntityFactory;
import com.niz.world.map.ChunkBuildJob;
import com.niz.world.map.ChunkTicket;
import com.niz.world.map.Map;
import com.niz.world.map.OverworldSystem;

/**
 * Generates one surface chunk. {@link #compute} runs the pure {@link SurfaceGenerator} on the world-job thread, into the
 * chunk's fresh map and a list of spawn records; {@link #commit} attaches the map and executes the records on the main
 * thread. A chunk of a space that was left meanwhile (a cancelled ticket) is not generated and is handed back.
 */
public final class SurfaceChunkJob extends ChunkBuildJob {
	private final SurfaceGenerator generator;
	private final List<SurfaceGenerator.Spawn> spawns = new ArrayList<SurfaceGenerator.Spawn>();

	public SurfaceChunkJob(OverworldSystem world, EngineNiz engine, ChunkTicket ticket, SurfaceGenerator generator) {
		super(world, engine, ticket);
		this.generator = generator;
	}

	@Override
	public void compute() {
		if (ticket.cancelled) return;
		Map map = ticket.map;
		generator.generate(ticket.cx, ticket.cy, map.tiles, map.backTiles, spawns);
		// The tile arrays were written directly: draw, collide and path-find the whole chunk.
		map.markAllDirty();
		setProgress(1f);
	}

	@Override
	public void commit() {
		if (!world.onFinishedMap(ticket)) return;
		for (int i = 0; i < spawns.size(); i++) {
			SurfaceGenerator.Spawn spawn = spawns.get(i);
			switch (spawn.kind) {
			case ENTER_DUNGEON:
				EntityFactory.spawnDungeonEntrance(engine, spawn.x, spawn.y, spawn.param);
				break;
			}
		}
		spawns.clear();
		world.onChunkEntitiesReady(ticket);
	}
}
