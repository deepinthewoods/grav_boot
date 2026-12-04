package com.niz.world.map;

/** Lifecycle of a streamed chunk. A chunk with no entry in {@link OverworldSystem}'s state map is simply not loaded. */
public enum ChunkState {
	/** A generator job is building it. */
	GENERATING,
	/** A load job is reading it from disk. */
	LOADING,
	/** Attached to the engine. */
	LOADED,
	/** Detached; its save job has not finished. It cannot be loaded again until the save commits. */
	SAVING
}
