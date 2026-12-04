package com.niz.world.map;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.Gdx;
import com.niz.world.WorldJob;

/**
 * Base of the jobs that fill a chunk the world asked for (generating it or loading it from disk). They carry the
 * chunk's {@link ChunkTicket}: if it is cancelled (the space was left) {@link #compute} may skip its work, and
 * {@link #commit} must hand the chunk back through {@link OverworldSystem#onFinishedMap(ChunkTicket)}, which does so
 * and returns false.
 */
public abstract class ChunkBuildJob implements WorldJob {
	protected final OverworldSystem world;
	protected final EngineNiz engine;
	protected final ChunkTicket ticket;
	private volatile float progress;

	protected ChunkBuildJob(OverworldSystem world, EngineNiz engine, ChunkTicket ticket) {
		this.world = world;
		this.engine = engine;
		this.ticket = ticket;
	}

	@Override
	public void prepare() {
	}

	@Override
	public boolean urgent() {
		return ticket.urgent;
	}

	@Override
	public float progress() {
		return progress;
	}

	/** For subclasses that report progress themselves (worker thread). */
	protected void setProgress(float progress) {
		this.progress = progress;
	}

	/** compute() threw: nothing was attached or spawned. The chunk is forgotten, so streaming asks for it again later. */
	@Override
	public void failed(Throwable error) {
		Gdx.app.error("chunk job", "Chunk " + ticket.cx + "," + ticket.cy + " of " + ticket.space + " failed, will retry");
		world.chunkJobFailed(ticket);
	}
}
