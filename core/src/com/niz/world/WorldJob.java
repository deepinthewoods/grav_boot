package com.niz.world;

/**
 * A unit of world work (generate a chunk, load it, save it) split into the parts that may run off the main thread and
 * the parts that must not. {@code WorkerSystem} runs the three phases in order:
 *
 * <ol>
 * <li>{@link #prepare} on the main thread, when the job is submitted: gather every input that lives in shared state
 *     (room catalog lookups, the active space's heights, entities to detach).</li>
 * <li>{@link #compute} on the world-job thread (or inline in synchronous mode): pure work on objects nobody else
 *     touches, plus file I/O. It must not touch the engine, {@code EntityFactory}, {@code Pools}, the {@code Data}
 *     pools, {@code MathUtils.random}, {@code Data.hash}, {@code getSystem}, or log through {@code Gdx.app}. Use a
 *     private {@code java.util.Random} and collect messages for {@link #commit}.</li>
 * <li>{@link #commit} on the main thread, in submission order: attach the map, spawn and publish entities, free pooled
 *     objects, bookkeeping.</li>
 * </ol>
 *
 * If {@link #compute} throws, {@link #commit} is not called: {@link #failed} is, on the main thread, with the exception.
 */
public interface WorldJob {
	/** Main thread, at submission. */
	void prepare();

	/** Worker thread. See the class comment for what it may touch. */
	void compute();

	/** Main thread, after {@link #compute} returned normally. */
	void commit();

	/**
	 * Main thread, instead of {@link #commit} when {@link #compute} threw. Must leave the world consistent: hand back
	 * what the job holds and make its chunk requestable again.
	 */
	void failed(Throwable error);

	/**
	 * True when the simulation is waiting for this job (the player is about to need its chunk): the worker pool runs and
	 * commits it ahead of the jobs that are not. May change while the job waits; read on both the main and the worker
	 * thread, so implementations must keep it in a volatile field.
	 */
	default boolean urgent() {
		return false;
	}

	/** 0..1, written by the worker thread (volatile) and read by the progress bar on the main thread. */
	float progress();
}
