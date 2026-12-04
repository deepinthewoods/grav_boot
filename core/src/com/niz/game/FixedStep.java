package com.niz.game;

/**
 * Turns frame time into fixed simulation ticks, and holds them while the world is stalled
 * ({@link GameLoopState#worldStalled}). The time of a stalled frame is dropped, not saved up, so the game does not
 * fast-forward when the chunks arrive.
 */
public final class FixedStep {
	private final GameEngine engine;
	private float accum;

	public FixedStep(GameEngine engine) {
		this.engine = engine;
	}

	/**
	 * Runs the ticks that {@code delta} seconds are worth: {@code beforeTick} (may be null), then {@code tick++} and
	 * {@code engine.update(timeStep)}, for each. Rendering is separate ({@code engine.render}), and keeps going.
	 * @return the number of ticks run
	 */
	public int advance(float delta, float timeStep, Runnable beforeTick) {
		if (engine.loop.worldStalled) {
			accum = 0f;
			return 0;
		}
		accum += delta;
		int ticks = 0;
		while (accum > timeStep) {
			if (beforeTick != null) beforeTick.run();
			engine.tick++;
			accum -= timeStep;
			engine.update(timeStep);
			ticks++;
		}
		return ticks;
	}
}
