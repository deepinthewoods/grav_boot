package com.niz.world.persistence;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pools;
import com.niz.world.WorldJob;
import com.niz.world.map.Map;
import com.niz.world.map.OverworldSystem;
import com.niz.world.map.Space;

/**
 * Saves a chunk that was detached from the world: its map and the entities detached with it. Nothing else references
 * them any more, so {@link #compute} (world-job thread) writes both files at leisure; {@link #commit} (main thread)
 * frees the entities and the map back to the engine's pools and tells the world the chunk is saved (it may be loaded
 * again). A save is never dropped, and if its computation fails the objects are still handed back.
 *
 * <p>The files are named when the job is made, because the active space may change before it runs. One world-job
 * thread runs jobs in order, so a chunk that is loaded again after this commits finds both files complete.
 */
public final class SaveChunkJob implements WorldJob {
	private static final String TAG = "save chunk job";

	private final OverworldSystem world;
	private final EngineNiz engine;
	private final Space space;
	private final int cx, cy;
	private final Map map;
	private Array<PooledEntity> entities;
	private final FileHandle mapFile, entityFile;
	/** What went wrong in {@link #compute}: logged by the main thread. Safe to read after compute (see WorkerSystem). */
	private final List<String> problems = new ArrayList<String>();
	private volatile float progress;
	private volatile boolean urgent;

	public SaveChunkJob(OverworldSystem world, EngineNiz engine, Space space, int cx, int cy, Map map,
			Array<PooledEntity> entities, FileHandle mapFile, FileHandle entityFile) {
		this.world = world;
		this.engine = engine;
		this.space = space;
		this.cx = cx;
		this.cy = cy;
		this.map = map;
		this.entities = entities;
		this.mapFile = mapFile;
		this.entityFile = entityFile;
	}

	@Override
	public void prepare() {
		// The map and entities were detached by the world before this was made. Make sure the component mappers the
		// entity writer reads are resolved on this (main) thread.
		ChunkIO.init();
	}

	@Override
	public void compute() {
		try {
			ChunkIO.writeMap(mapFile, map);
		} catch (IOException e) {
			// The previous file (if any) is still intact because writes go through a temp file. Keep the world running.
			problems.add("Could not save " + mapFile.path() + ": " + e);
		}
		progress = .5f;
		try {
			ChunkIO.writeEntities(entityFile, entities, problems);
		} catch (IOException e) {
			problems.add("Could not save " + entityFile.path() + ": " + e);
		}
		progress = 1f;
	}

	@Override
	public void commit() {
		for (int i = 0; i < problems.size(); i++) Gdx.app.error(TAG, problems.get(i));
		release();
	}

	@Override
	public void failed(Throwable error) {
		release();
	}

	private void release() {
		for (int i = 0; i < entities.size; i++) engine.freeEntity(entities.get(i));
		entities.clear();
		Pools.free(entities);
		entities = null;
		world.onFinishedSave(space, map, cx, cy);
	}

	@Override
	public float progress() {
		return progress;
	}

	/** True when this job saves the chunk {@code (cx, cy)} of {@code other}. */
	public boolean saves(Space other, int cx, int cy) {
		return this.cx == cx && this.cy == cy && space.sameAs(other);
	}

	/** The chunk is needed again before this save is done: run it ahead of the other jobs. */
	public void prioritize() {
		urgent = true;
	}

	@Override
	public boolean urgent() {
		return urgent;
	}
}
