package com.niz.world.persistence;

import java.io.IOException;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.niz.game.entity.EntityRestorer;
import com.niz.util.Data;
import com.niz.world.map.ChunkBuildJob;
import com.niz.world.map.ChunkTicket;
import com.niz.world.map.OverworldSystem;

/**
 * Loads a chunk from its files. {@link #compute} (world-job thread) reads the {@code .map} into the chunk's fresh map
 * and the {@code .ent} into bytes; {@link #commit} (main thread) attaches the map, deserializes the entities (that
 * creates pooled entities, so it needs the main thread) and publishes them. The world only checked that the map file
 * exists; {@link ChunkIO#readMap} validates it (on the worker thread) and marks the map fully dirty. An unusable file is
 * set aside as {@code .bad} and the job fails, so the chunk is generated afresh when it is asked for again.
 */
public final class LoadChunkJob extends ChunkBuildJob {
	private final FileHandle mapFile, entityFile;
	private byte[] entityBytes;

	public LoadChunkJob(OverworldSystem world, EngineNiz engine, ChunkTicket ticket, FileHandle mapFile,
			FileHandle entityFile) {
		super(world, engine, ticket);
		this.mapFile = mapFile;
		this.entityFile = entityFile;
	}

	@Override
	public void compute() {
		if (ticket.cancelled) return;
		try {
			ChunkIO.readMap(mapFile, ticket.map);
		} catch (IOException e) {
			// Unusable (another format or chunk size, truncated): set it aside, so that asking for the chunk again
			// generates it instead of failing the same way for ever.
			try {
				mapFile.moveTo(mapFile.sibling(mapFile.name() + ".bad"));
			} catch (RuntimeException moveFailure) {
				// still reported below
			}
			throw new GdxRuntimeException("Cannot load chunk " + mapFile.path() + ", set aside as .bad", e);
		}
		setProgress(.5f);
		entityBytes = ChunkIO.readEntityBytes(entityFile);
		setProgress(1f);
	}

	@Override
	public void commit() {
		if (!world.onFinishedMap(ticket)) return;
		Array<PooledEntity> entities = Data.entityArrayPool.obtain();
		ChunkIO.readEntities(entityBytes, entityFile.path(), engine, entities);
		for (int i = 0; i < entities.size; i++) EntityRestorer.publish(engine, entities.get(i));
		entities.clear();
		Data.entityArrayPool.free(entities);
		entityBytes = null;
		world.onChunkEntitiesReady(ticket);
	}
}
