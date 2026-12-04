package com.niz.world.map;

/**
 * A chunk job's claim on a chunk of one space. {@link OverworldSystem} opens one per chunk it asks to be generated or
 * loaded, and the job's actions all carry it. When the player travels to another space the tickets still outstanding
 * are {@link #cancelled}: a job still computing may stop early, and its commit hands the map back instead of attaching
 * it to the new space. Save jobs have no ticket, they are never cancelled.
 */
public final class ChunkTicket {
	public final Space space;
	public final int cx, cy;
	/** The chunk the job fills. Freed by the world when the ticket is dropped. */
	public final Map map;
	/**
	 * Set (on the main thread) when the space was left before the chunk was ready. The job's worker thread reads it to
	 * stop early, hence volatile. The job's commit drops the chunk.
	 */
	public volatile boolean cancelled;
	/** Set (on the main thread) when the simulation is waiting for this chunk; its job then jumps the queue. */
	public volatile boolean urgent;
	/** Set once the chunk is ready (entities included) or the ticket was dropped. */
	boolean closed;

	ChunkTicket(Space space, int cx, int cy, Map map) {
		this.space = space;
		this.cx = cx;
		this.cy = cy;
		this.map = map;
	}
}
