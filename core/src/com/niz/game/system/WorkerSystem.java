package com.niz.game.system;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.niz.game.FrameSystem;
import com.badlogic.gdx.utils.Array;
import com.niz.util.Data;
import com.niz.game.action.core.Action;
import com.niz.game.action.core.ActionList;
import com.niz.game.action.core.ProgressAction;
import com.niz.game.entity.EntityFactory;
import com.niz.game.entity.EntityRestorer;
import com.niz.util.IDisposeable;
import com.niz.world.WorldJob;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.GdxRuntimeException;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * Runs two kinds of background work.
 * <ul>
 * <li>The <b>action queue</b> ({@link #addWorker}): {@link ActionList} workers that advance one at a time on the main
 *     thread. For work that needs GL or the engine: the bootstrap phases and the animation set-up.</li>
 * <li>The <b>world-job pipeline</b> ({@link #submit}): {@link WorldJob}s (chunk generation, loading, saving).
 *     {@code prepare} runs at submission on the main thread, {@code compute} on one daemon worker thread, {@code commit}
 *     on the main thread in {@link #update}, one completed job per update, in submission order. The single worker thread
 *     runs one job at a time. Jobs that report {@link WorldJob#urgent()} (the chunks the player is about to need) jump the
 *     queue, both for computing and for committing; otherwise it is first come, first served. In <b>synchronous mode</b> ({@link #setThreaded}{@code (false)}:
 *     headless tests, golden runs) {@code compute} and {@code commit} run inline in {@link #update}, one job per update,
 *     which is deterministic.</li>
 * </ul>
 */
public class WorkerSystem extends FrameSystem implements IDisposeable {
	private static final String TAG = "worker system";

	/** A submitted job and where it is in the pipeline. */
	private static final class PendingJob {
		final WorldJob job;
		int progressBar = -1;
		/** Whether it computes on the worker thread (else inline, in synchronous mode). Fixed at submission. */
		final boolean threaded;
		/** True once it was put on the worker thread's queue; always false for a job that runs inline (synchronous mode). */
		boolean queued;
		/** Written by whoever ran {@code compute}, after it returned or threw: publishes the job's results. */
		volatile boolean computed;
		/** Counted down when {@code compute} is over, for {@link #drainAll}. */
		final CountDownLatch done = new CountDownLatch(1);
		volatile Throwable error;
		/** Artificial delay before computing on the worker thread, for provoking stalls in live checks. */
		final long delayMs;

		PendingJob(WorldJob job, boolean threaded, long delayMs) {
			this.job = job;
			this.threaded = threaded;
			this.delayMs = threaded ? delayMs : 0;
		}

		void runCompute() {
			try {
				if (delayMs > 0) {
					try {
						Thread.sleep(delayMs);
					} catch (InterruptedException e) {
						Thread.currentThread().interrupt();
					}
				}
				job.compute();
			} catch (Throwable t) {
				error = t;
			} finally {
				computed = true;
				done.countDown();
			}
		}
	}

	ComponentMapper<ActionList> actM = ComponentMapper.getFor(ActionList.class);
	private final Array<Entity> queue = new Array<>();
	private final Array<Array<PooledEntity>> entityAddQueue = new Array<>();
	private Entity current;
	public ProgressBarSystem progressSys;
	private EngineNiz engine;
	private boolean waitToAddEntities = true;
	public boolean allPaused;
	private final Array<PendingJob> jobs = new Array<PendingJob>();
	private boolean threaded;
	private long jobDelayMs;
	private ExecutorService executor;
	/** Threaded jobs handed over but not yet started. Guarded by itself: the worker thread takes the next one from it. */
	private final ArrayList<PendingJob> startable = new ArrayList<PendingJob>();
	/**
	 * Urgent jobs are committed back to back until this much main-thread time is spent (at least one per update); the
	 * rest of the queue commits one job per update.
	 */
	private static final long URGENT_COMMIT_BUDGET_NANOS = 6_000_000L;

	@Override
	public void addedToEngine(Engine engine) {
		this.engine = (EngineNiz) engine;
	}

	@Override
	public void update(float deltaTime) {
		allPaused = current == null && queue.size == 0 && jobs.size == 0;
		if (current != null) {
			// Loading and I/O advance one work unit, independent of simulation time.
			ActionList act = actM.get(current);
			act.update(0f);
			if (act.actions.isEmpty()) {
				engine.freeEntity((PooledEntity) current);
				current = null;
			}
		} else if (queue.size > 0) {
			current = queue.removeIndex(0);
		}
		updateJobs();
		if (!waitToAddEntities || (current == null && queue.size == 0 && jobs.size == 0)) {
			waitToAddEntities = false;
			publishWaitingEntities();
		}
	}

	/** True when world jobs compute on the worker thread; false when they run inline, one per update. */
	public boolean isThreaded() {
		return threaded;
	}

	/**
	 * Chooses threaded or synchronous world jobs. Jobs already submitted keep the mode they were submitted in. Headless
	 * tests and golden runs use synchronous mode; the game uses threaded mode.
	 */
	public void setThreaded(boolean threaded) {
		this.threaded = threaded;
	}

	/**
	 * Makes every job submitted from now on wait this long on the worker thread before it computes. A development aid
	 * for forcing slow chunk streaming; never set by the game itself. Ignored in synchronous mode.
	 */
	public void setJobDelayMs(long delayMs) {
		this.jobDelayMs = delayMs;
	}

	/** Number of world jobs submitted and not yet committed (computing, queued, or waiting for their commit). */
	public int pendingJobs() {
		return jobs.size;
	}

	/**
	 * Submits a world job: {@link WorldJob#prepare} runs now on the calling (main) thread, then the job computes on the
	 * worker thread (or inline in synchronous mode) and commits on the main thread in {@link #update}, in submission order.
	 */
	public void submit(WorldJob job) {
		PendingJob pending = new PendingJob(job, threaded, jobDelayMs);
		job.prepare();
		if (progressSys != null) pending.progressBar = progressSys.registerForProgressBar();
		jobs.add(pending);
		allPaused = false;
	}

	/**
	 * Hands the submitted jobs to the worker thread, in submission order. This is not done at submission but at the next
	 * update: a job is often submitted from inside an engine update, right after its entities were detached, and the
	 * engine applies such removals (with their listeners) only after the submitting system returns. Starting a little
	 * later guarantees the worker never sees an entity the main thread is still dismantling.
	 */
	private void startJobs() {
		for (int i = 0; i < jobs.size; i++) {
			PendingJob pending = jobs.get(i);
			if (!pending.threaded || pending.queued) continue;
			if (executor == null) {
				executor = Executors.newSingleThreadExecutor(runnable -> {
					Thread thread = new Thread(runnable, "world-jobs");
					thread.setDaemon(true);
					return thread;
				});
			}
			pending.queued = true;
			synchronized (startable) {
				startable.add(pending);
			}
			// One task per job; each runs whichever waiting job is most urgent at the moment the thread is free.
			executor.execute(this::computeNext);
		}
	}

	/** Worker thread: computes the most urgent waiting job (the earliest submitted among equals). */
	private void computeNext() {
		PendingJob next;
		synchronized (startable) {
			int best = 0;
			for (int i = 0; i < startable.size(); i++) {
				if (startable.get(i).job.urgent()) {
					best = i;
					break;
				}
			}
			next = startable.remove(best);
		}
		next.runCompute();
	}

	/**
	 * Commits one finished job per update (in synchronous mode: runs it first), normally the one at the head of the queue,
	 * in submission order. Pacing the commits spreads their main-thread cost, and the cost of drawing the chunks they
	 * attach, over frames. Committing every finished job at once made a burst of new chunks hitch the frame: in a
	 * 60-teleport stress run about 45 frames over 25 ms, against about 20 paced.
	 * <p>Urgent jobs ({@link WorldJob#urgent()}) go first, wherever they are in the queue, and several may commit in one
	 * update (within {@link #URGENT_COMMIT_BUDGET_NANOS}): the simulation is paused until they are in.
	 */
	private void updateJobs() {
		if (jobs.size == 0) return;
		startJobs();
		if (progressSys != null) {
			for (int i = 0; i < jobs.size; i++) {
				PendingJob pending = jobs.get(i);
				if (pending.progressBar >= 0) progressSys.setProgressBar(pending.progressBar, pending.job.progress());
			}
		}
		long start = System.nanoTime();
		int committed = 0;
		while (jobs.size > 0) {
			PendingJob next = nextToCommit();
			if (next == null) return;
			boolean urgent = next.job.urgent();
			if (committed > 0 && !urgent) return;
			if (!next.threaded && !next.computed) next.runCompute();
			jobs.removeValue(next, true);
			finish(next);
			committed++;
			if (!urgent || System.nanoTime() - start > URGENT_COMMIT_BUDGET_NANOS) return;
		}
	}

	/** The job to commit next, or null when nothing is ready: an urgent one if any is, else the head of the queue. */
	private PendingJob nextToCommit() {
		for (int i = 0; i < jobs.size; i++) {
			PendingJob pending = jobs.get(i);
			if (pending.job.urgent() && (!pending.threaded || pending.computed)) return pending;
		}
		PendingJob head = jobs.first();
		// Still on the worker thread: the others are behind it anyway (or not urgent).
		return !head.threaded || head.computed ? head : null;
	}

	/** Main thread: the job's commit, or its failure handler when compute threw. */
	private void finish(PendingJob pending) {
		try {
			Throwable error = pending.error;
			if (error != null) {
				Gdx.app.error(TAG, "World job " + pending.job.getClass().getSimpleName() + " failed: " + error, error);
				pending.job.failed(error);
			} else {
				pending.job.commit();
			}
		} finally {
			if (pending.progressBar >= 0 && progressSys != null) progressSys.deregisterProgressBar(pending.progressBar);
		}
	}

	@Override
	public void dispose() {
		if (executor == null) return;
		executor.shutdown();
		try {
			if (!executor.awaitTermination(3, TimeUnit.SECONDS)) executor.shutdownNow();
		} catch (InterruptedException e) {
			executor.shutdownNow();
			Thread.currentThread().interrupt();
		}
		executor = null;
	}

	public void addWorker(Entity e){
		actM.get(e).engine = engine;
		actM.get(e).inserted(e);
		queue.add(e);
		Action a = actM.get(e).actions.getFirst();
		if (a instanceof ProgressAction){
			ProgressAction p = (ProgressAction) a;
			p.progressBarIndex = progressSys.registerForProgressBar();
		}
		allPaused = false;
		//Gdx.app.log(TAG, "add worker");

	}
	
	

	/**
	 * Runs every running and queued worker and world job to completion right now (waiting for the worker thread, so
	 * loads, generations and saves all finish and commit in submission order), then publishes the entities waiting to be
	 * added and applies the engine operations that produced. Call it outside {@code engine.update}: when pausing or
	 * disposing, and in headless code that wants a settled world.
	 */
	public void drainAll() {
		while (current != null || queue.size > 0 || jobs.size > 0) {
			if (current != null || queue.size > 0) {
				if (current == null) current = queue.removeIndex(0);
				ActionList act = actM.get(current);
				act.update(0f);
				if (act.actions.isEmpty()) {
					engine.freeEntity((PooledEntity) current);
					current = null;
				}
				continue;
			}
			startJobs();
			PendingJob head = jobs.removeIndex(0);
			if (head.threaded) {
				try {
					head.done.await();
				} catch (InterruptedException e) {
					Thread.currentThread().interrupt();
					throw new GdxRuntimeException("Interrupted while waiting for " + head.job.getClass().getSimpleName(), e);
				}
			} else if (!head.computed) {
				head.runCompute();
			}
			finish(head);
		}
		publishWaitingEntities();
		engine.flushOperations();
		waitToAddEntities = false;
		allPaused = true;
	}

	private void publishWaitingEntities() {
		while (entityAddQueue.size > 0) {
			Array<PooledEntity> arr = entityAddQueue.pop();
			for (PooledEntity e : arr) EntityRestorer.publish(engine, e);
			arr.clear();
			Data.entityArrayPool.free(arr);
		}
	}

	public void addWorker(ProgressAction action) {
		allPaused = false;
		addWorker(EntityFactory.worker(engine, action));
	}

	public void addEntities(Array<PooledEntity> arr) {
		entityAddQueue.add(arr);
	}

	public void setWaitToAddEntities(boolean wait) {
		waitToAddEntities = wait;
	}
}
