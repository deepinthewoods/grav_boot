package com.mygdx.game.desktop.bridge;

import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Pixmap;
import com.badlogic.gdx.graphics.PixmapIO;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.utils.BufferUtils;
import com.badlogic.gdx.utils.ScreenUtils;
import com.mygdx.game.desktop.bridge.BridgeServer.BadRequest;
import com.mygdx.game.desktop.bridge.BridgeServer.Conflict;
import com.mygdx.game.desktop.bridge.BridgeServer.Params;
import com.niz.GameInstance;
import com.niz.Main;
import com.niz.system.ZoomSystem;
import com.niz.component.Light;
import com.niz.component.Physics;
import com.niz.component.Player;
import com.niz.component.Health;
import com.niz.component.Position;
import com.niz.component.SpriteAnimation;
import com.niz.system.WorkerSystem;
import com.niz.ui.edgeUI.MainMenu;

import java.io.File;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * In-process debug bridge: HTTP endpoints for screenshots, UI inspection, input injection and pause/step.
 * Enabled with -Dbridge=true. The render hook ({@link #beforeRender()} / {@link #afterRender()}) runs on the GL thread,
 * so command execution and frame counting are exact.
 */
public final class DebugBridge {
	static volatile DebugBridge instance;

	private static final float DEFAULT_STEP_DT = 1f / 60f;

	private final Main main;
	private final BridgeServer server = new BridgeServer();
	private final File outDir;
	private BridgeInput input;

	// --- frame state (mutated only on the GL thread)
	private volatile long frame;
	private volatile long renders;
	private final boolean golden = Boolean.getBoolean("golden");
	private volatile boolean paused = golden;
	private byte[] steppedPixels;
	private volatile float fixedDt;
	private int stepRemaining;
	private float stepDt = DEFAULT_STEP_DT;
	private CompletableFuture<Object> stepOut;
	private boolean advancing = true;
	private float currentDelta;

	private static final class Task {
		final long due;
		final Runnable run;

		Task(long due, Runnable run) {
			this.due = due;
			this.run = run;
		}
	}

	private static final class Shot {
		String path;
		boolean ui;
		CompletableFuture<Object> out;
	}

	private final List<Task> tasks = new ArrayList<Task>();
	private final List<Shot> shots = new ArrayList<Shot>();
	private long lastShotFrame = -1;
	private int shotSeq;
	private Family playerFamily;

	private DebugBridge(Main main, File outDir) {
		this.main = main;
		this.outDir = outDir;
	}

	// ====================================================================== lifecycle

	/** Installs the bridge: log capture, input wrapper, HTTP server. Call on the GL thread before Main.create(). */
	public static DebugBridge install(Main main) {
		String dir = System.getProperty("bridge.outDir");
		File outDir;
		if (dir != null) {
			outDir = new File(dir);
		} else {
			File wd = new File(System.getProperty("user.dir")).getAbsoluteFile();
			File root = wd;
			if (wd.getName().equals("assets") && wd.getParentFile() != null && wd.getParentFile().getName().equals("android")) root = wd.getParentFile().getParentFile();
			outDir = new File(root, "build/bridge");
		}
		DebugBridge b = new DebugBridge(main, outDir);
		instance = b;
		BridgeLog.install(outDir);
		Gdx.app.setApplicationLogger(BridgeLog.wrap(Gdx.app.getApplicationLogger()));
		b.input = new BridgeInput(Gdx.input);
		Gdx.input = b.input;
		b.registerEndpoints();
		int port = Integer.getInteger("bridge.port", 7777);
		try {
			b.server.start(port);
			BridgeLog.add("bridge", "debug bridge listening on http://127.0.0.1:" + port + " outDir=" + outDir);
			System.out.println("[bridge] listening on http://127.0.0.1:" + port + " outDir=" + outDir);
		} catch (Exception e) {
			BridgeLog.add("error", "debug bridge failed to start on port " + port + ": " + e);
			System.err.println("[bridge] failed to start on port " + port + ": " + e);
		}
		return b;
	}

	public void dispose() {
		server.stop();
	}

	void onGlThreadDied(Throwable t) {
		glDead = true;
		server.markDead("GL thread died: " + t + " (see /log)");
	}

	// ====================================================================== render hook

	/** Start of every render: run queued commands, then input events due this frame. */
	public void beforeRender() {
		renders++;
		server.drain();
		advancing = !paused || stepRemaining > 0;
		if (advancing) {
			if (stepRemaining > 0) currentDelta = stepDt;
			else currentDelta = fixedDt > 0 ? fixedDt : Gdx.graphics.getDeltaTime();
			input.beginFrame();
			runDueTasks();
		} else {
			currentDelta = 0f;
		}
	}

	/** Delta to hand to the game this render (0 while paused and not stepping). */
	public float frameDelta() {
		return currentDelta;
	}

	/** End of every render, after drawing and before the buffer swap: service screenshots, advance the frame counter. */
	public void afterRender() {
		// A paused LWJGL loop still swaps buffers. Preserve the final stepped frame before swap.
		if (golden && stepRemaining == 1)
			steppedPixels = ScreenUtils.getFrameBufferPixels(0, 0, Gdx.graphics.getWidth(), Gdx.graphics.getHeight(), true);
		if (!shots.isEmpty()) {
			List<Shot> pending = new ArrayList<Shot>(shots);
			shots.clear();
			for (Shot s : pending) {
				try {
					s.out.complete(capture(s));
				} catch (Throwable t) {
					s.out.completeExceptionally(t);
				}
			}
		}
		if (advancing) {
			input.endFrame();
			frame++;
			if (stepRemaining > 0 && --stepRemaining == 0 && stepOut != null) {
				CompletableFuture<Object> o = stepOut;
				stepOut = null;
				o.complete(state(false));
			}
		}
	}

	private void runDueTasks() {
		while (true) {
			Task due = null;
			for (int i = 0; i < tasks.size(); i++) {
				if (tasks.get(i).due <= frame) {
					due = tasks.remove(i);
					break;
				}
			}
			if (due == null) return;
			try {
				due.run.run();
			} catch (Throwable t) {
				BridgeLog.add("error", "bridge task failed: " + BridgeLog.stack(t));
			}
		}
	}

	private void schedule(int offsetFrames, Runnable r) {
		tasks.add(new Task(frame + offsetFrames, r));
	}

	/**
	 * Completes {@code out} with {@code info} once the last scheduled event (at {@code lastOffset}) has been delivered and
	 * one more frame rendered. While paused the events only fire as frames are stepped, so respond immediately.
	 */
	private void respondAfter(final CompletableFuture<Object> out, int lastOffset, final Map<String, Object> info) {
		if (paused) {
			info.put("queued", true);
			info.put("paused", true);
			info.put("stepsNeeded", lastOffset + 1);
			out.complete(info);
		} else {
			schedule(lastOffset + 1, new Runnable() {
				@Override
				public void run() {
					info.put("done", true);
					info.put("frame", frame);
					out.complete(info);
				}
			});
		}
	}

	// ====================================================================== helpers

	private Stage stage() {
		if (main.getGames().size == 0) throw new Conflict("no game instance yet");
		Stage s = main.getGames().get(0).getStage();
		if (s == null) throw new Conflict("stage not created yet (game still loading)");
		return s;
	}

	private Map<String, Object> window() {
		return BridgeJson.obj("w", Gdx.graphics.getWidth(), "h", Gdx.graphics.getHeight());
	}

	private Map<String, Object> state(boolean full) {
		Map<String, Object> m = BridgeJson.obj(
			"frame", frame,
			"renders", renders,
			"paused", paused,
			"stepRemaining", stepRemaining,
			"fixedDt", fixedDt,
			"fps", Gdx.graphics.getFramesPerSecond(),
			"window", window(),
			"pendingTasks", tasks.size());
		if (!full) return m;
		m.put("input", input.describeState());
		if (main.getGames().size > 0) {
			GameInstance g = main.getGames().get(0);
			if (g.engine != null) {
				m.put("tick", g.engine.tick);
				m.put("entities", g.engine.getEntities().size());
				WorkerSystem ws = g.engine.getSystem(WorkerSystem.class);
				if (ws != null) m.put("loading", !ws.allPaused);
				if (playerFamily == null) playerFamily = Family.one(Player.class).get();
				ImmutableArray<Entity> players = g.engine.getEntitiesFor(playerFamily);
				m.put("players", players.size());
				if (players.size() > 0) {
					if (golden) {
						Physics physics = players.get(0).getComponent(Physics.class);
						m.put("grounded", physics != null && physics.onGround);
						m.put("zoom", g.viewState.zoom);
						m.put("facing", players.get(0).getComponent(SpriteAnimation.class).left ? "left" : "right");
					}
					Position pos = players.get(0).getComponent(Position.class);
					if (pos != null) m.put("player", BridgeJson.obj("x", pos.pos.x, "y", pos.pos.y, "tileX", (int) Math.floor(pos.pos.x), "tileY", (int) Math.floor(pos.pos.y)));
				}
			}
			Stage st = g.getStage();
			m.put("stageActors", st == null ? 0 : UiDump.countActors(st.getRoot()));
			m.put("mainMenuShowing", mainMenuShowing(g, st));
			m.put("showingLogo", readBool(g, "showingLogo"));
			m.put("gamePaused", g.engine != null && g.engine.loop.paused);
		}
		return m;
	}

	private static Boolean readBool(Object o, String field) {
		try {
			Field f = o.getClass().getDeclaredField(field);
			f.setAccessible(true);
			return f.getBoolean(o);
		} catch (Throwable t) {
			return null;
		}
	}

	private static Boolean mainMenuShowing(GameInstance g, Stage st) {
		if (st == null) return false;
		try {
			Field f = GameInstance.class.getDeclaredField("mainMenuScreen");
			f.setAccessible(true);
			MainMenu mm = (MainMenu) f.get(g);
			if (mm == null) return false;
			return st.getActors().contains(mm.getTable(), false);
		} catch (Throwable t) {
			return null;
		}
	}

	private File resolveShotPath(String param) {
		File shotsDir = new File(outDir, "shots");
		if (param == null || param.isEmpty()) {
			String name = "shot-" + frame;
			if (frame == lastShotFrame) name += "-" + (++shotSeq);
			else shotSeq = 0;
			lastShotFrame = frame;
			return new File(shotsDir, name + ".png");
		}
		File f = new File(param);
		if (!f.isAbsolute()) f = new File(shotsDir, param);
		return f;
	}

	private Map<String, Object> capture(Shot s) {
		File file = resolveShotPath(s.path).getAbsoluteFile();
		if (!file.getName().toLowerCase().endsWith(".png")) file = new File(file.getPath() + ".png");
		file.getParentFile().mkdirs();
		int w = Gdx.graphics.getWidth(), h = Gdx.graphics.getHeight();
		byte[] px = golden && paused && steppedPixels != null ? steppedPixels : ScreenUtils.getFrameBufferPixels(0, 0, w, h, true);
		for (int i = 3; i < px.length; i += 4) px[i] = (byte) 0xFF; // framebuffer alpha is not meaningful
		Pixmap pm = new Pixmap(w, h, Pixmap.Format.RGBA8888);
		try {
			BufferUtils.copy(px, 0, pm.getPixels(), px.length);
			PixmapIO.writePNG(new FileHandle(file), pm);
		} finally {
			pm.dispose();
		}
		Map<String, Object> m = BridgeJson.obj("path", file.getPath().replace('\\', '/'), "w", w, "h", h, "frame", frame, "paused", paused);
		if (s.ui) {
			try {
				m.put("ui", UiDump.dump(stage(), false));
			} catch (RuntimeException e) {
				m.put("uiError", e.getMessage());
			}
		}
		return m;
	}

	private int[] parseKeys(Params p) {
		if (p.has("code")) {
			String[] parts = p.get("code").split(",");
			int[] r = new int[parts.length];
			for (int i = 0; i < parts.length; i++) {
				try { r[i] = Integer.parseInt(parts[i].trim()); } catch (NumberFormatException e) { throw new BadRequest("bad key code: " + parts[i]); }
			}
			return r;
		}
		String[] parts = p.req("key").split(",");
		int[] r = new int[parts.length];
		for (int i = 0; i < parts.length; i++) r[i] = BridgeInput.keyCode(parts[i]);
		return r;
	}

	// ====================================================================== endpoints

	private void registerEndpoints() {
		final BridgeServer s = server;
		if (golden) {
			s.route("/golden/health", (p, out) -> {
				GameInstance game = main.getGames().first();
				Entity player = game.engine.getEntitiesFor(Family.all(Player.class, Health.class).get()).first();
				Health health = player.getComponent(Health.class);
				health.health = p.getInt("value", health.health);
				out.complete(BridgeJson.obj("health", health.health, "maxHealth", health.maxHealth));
			});
			s.route("/golden/left-edge", (p, out) -> {
				GameInstance game = main.getGames().first();
				Entity player = game.engine.getEntitiesFor(Family.all(Player.class, Position.class).get()).first();
				// Fractional even after conversion to pixels, so floor and cast differ.
				player.getComponent(Position.class).pos.x = -1.4f;
				out.complete(BridgeJson.obj("ok", true));
			});
			s.route("/golden/light", (p, out) -> {
				GameInstance game = main.getGames().first();
				Entity player = game.engine.getEntitiesFor(Family.all(Player.class, Position.class).get()).first();
				Entity light = game.engine.createEntity();
				Position pos = game.engine.createComponent(Position.class);
				pos.pos.set(player.getComponent(Position.class).pos).add(16, 3);
				light.add(pos);
				light.add(game.engine.createComponent(Light.class));
				game.engine.addEntity(light);
				out.complete(BridgeJson.obj("x", pos.pos.x, "y", pos.pos.y));
			});
			s.route("/golden/zoom", (p, out) -> {
				float factor = p.getFloat("factor", 1f);
				main.getGames().first().engine.getSystem(ZoomSystem.class).scaleBy(factor);
				out.complete(BridgeJson.obj("factor", factor));
			});
		}

		s.route("/ping", (p, out) -> out.complete(BridgeJson.obj("ok", true, "frame", frame, "paused", paused, "width", Gdx.graphics.getWidth(), "height", Gdx.graphics.getHeight())));

		s.route("/state", (p, out) -> out.complete(state(true)));

		s.route("/ui", (p, out) -> out.complete(UiDump.dump(stage(), p.getBool("all", false))));

		s.route("/screenshot", (p, out) -> {
			Shot shot = new Shot();
			shot.path = p.get("path");
			shot.ui = p.getBool("ui", false);
			shot.out = out;
			shots.add(shot);
		});

		s.route("/click", (p, out) -> {
			int frames = Math.max(1, p.getInt("frames", 1));
			final int button = p.getInt("button", 0), pointer = p.getInt("pointer", 0);
			float x, y;
			Map<String, Object> info = BridgeJson.obj();
			String selector = p.has("actor") ? p.get("actor") : p.has("text") ? "text=" + p.get("text") : p.has("name") ? "name=" + p.get("name") : p.has("path") ? "path=" + p.get("path") : null;
			if (selector != null) {
				List<UiDump.Match> ms = UiDump.find(stage(), selector, p.getBool("all", false));
				if (ms.isEmpty()) throw new BadRequest("no visible actor matches '" + selector + "' (see /ui)");
				UiDump.Match m = ms.get(0);
				for (UiDump.Match c : ms) {
					if (c.actor.getTouchable() != com.badlogic.gdx.scenes.scene2d.Touchable.disabled) { m = c; break; }
				}
				x = m.centerX();
				y = m.centerY();
				info.put("clicked", BridgeJson.obj("id", m.id, "class", UiDump.className(m.actor), "name", m.actor.getName(), "text", UiDump.textOf(m.actor), "matches", ms.size()));
			} else {
				x = p.getFloat("x", Float.NaN);
				y = p.getFloat("y", Float.NaN);
				if (Float.isNaN(x) || Float.isNaN(y)) throw new BadRequest("click needs x,y or actor=/text=/name=/path=");
			}
			final int ix = Math.round(x), iy = Math.round(y);
			info.put("x", ix);
			info.put("y", iy);
			info.put("frames", frames);
			schedule(0, () -> {
				input.injectMouseMoved(ix, iy);
				input.injectTouchDown(ix, iy, pointer, button);
			});
			schedule(frames, () -> input.injectTouchUp(ix, iy, pointer, button));
			respondAfter(out, frames, info);
		});

		s.route("/down", (p, out) -> {
			final int button = p.getInt("button", 0), pointer = p.getInt("pointer", 0);
			final int x = p.has("x") ? p.getInt("x", 0) : input.getX(), y = p.has("y") ? p.getInt("y", 0) : input.getY();
			schedule(0, () -> {
				input.injectMouseMoved(x, y);
				input.injectTouchDown(x, y, pointer, button);
			});
			respondAfter(out, 0, BridgeJson.obj("x", x, "y", y, "button", button));
		});

		s.route("/up", (p, out) -> {
			final int button = p.getInt("button", 0), pointer = p.getInt("pointer", 0);
			final int x = p.has("x") ? p.getInt("x", 0) : input.getX(), y = p.has("y") ? p.getInt("y", 0) : input.getY();
			schedule(0, () -> input.injectTouchUp(x, y, pointer, button));
			respondAfter(out, 0, BridgeJson.obj("x", x, "y", y, "button", button));
		});

		s.route("/move", (p, out) -> {
			final int pointer = p.getInt("pointer", 0);
			final int x = p.reqInt("x"), y = p.reqInt("y");
			schedule(0, () -> {
				if (input.isVirtualTouched(pointer)) input.injectTouchDragged(x, y, pointer);
				else input.injectMouseMoved(x, y);
			});
			respondAfter(out, 0, BridgeJson.obj("x", x, "y", y));
		});

		s.route("/drag", (p, out) -> {
			final int x1 = p.reqInt("x1"), y1 = p.reqInt("y1"), x2 = p.reqInt("x2"), y2 = p.reqInt("y2");
			final int n = Math.max(1, p.getInt("frames", 10)), button = p.getInt("button", 0), pointer = p.getInt("pointer", 0);
			schedule(0, () -> {
				input.injectMouseMoved(x1, y1);
				input.injectTouchDown(x1, y1, pointer, button);
			});
			for (int i = 1; i <= n; i++) {
				final int px = x1 + Math.round((x2 - x1) * (i / (float) n)), py = y1 + Math.round((y2 - y1) * (i / (float) n));
				schedule(i, () -> input.injectTouchDragged(px, py, pointer));
			}
			schedule(n + 1, () -> input.injectTouchUp(x2, y2, pointer, button));
			respondAfter(out, n + 1, BridgeJson.obj("from", BridgeJson.obj("x", x1, "y", y1), "to", BridgeJson.obj("x", x2, "y", y2), "frames", n));
		});

		s.route("/scroll", (p, out) -> {
			final int amount = p.reqInt("amount");
			schedule(0, () -> input.injectScrolled(amount));
			respondAfter(out, 0, BridgeJson.obj("amount", amount));
		});

		s.route("/key", (p, out) -> {
			final int[] keys = parseKeys(p);
			final int frames = Math.max(1, p.getInt("frames", 1));
			schedule(0, () -> { for (int k : keys) input.injectKeyDown(k); });
			schedule(frames, () -> { for (int k : keys) input.injectKeyUp(k); });
			respondAfter(out, frames, BridgeJson.obj("keys", keyList(keys), "frames", frames));
		});

		s.route("/keydown", (p, out) -> {
			final int[] keys = parseKeys(p);
			schedule(0, () -> { for (int k : keys) input.injectKeyDown(k); });
			respondAfter(out, 0, BridgeJson.obj("keys", keyList(keys)));
		});

		s.route("/keyup", (p, out) -> {
			final int[] keys = parseKeys(p);
			schedule(0, () -> { for (int k : keys) input.injectKeyUp(k); });
			respondAfter(out, 0, BridgeJson.obj("keys", keyList(keys)));
		});

		s.route("/type", (p, out) -> {
			final String text = p.req("text");
			schedule(0, () -> { for (int i = 0; i < text.length(); i++) input.injectKeyTyped(text.charAt(i)); });
			respondAfter(out, 0, BridgeJson.obj("typed", text));
		});

		s.route("/clear", (p, out) -> {
			int n = tasks.size();
			tasks.clear();
			input.releaseAll();
			out.complete(BridgeJson.obj("ok", true, "droppedTasks", n));
		});

		s.route("/pause", (p, out) -> {
			paused = true;
			out.complete(state(false));
		});

		s.route("/resume", (p, out) -> {
			paused = false;
			stepRemaining = 0;
			if (stepOut != null) {
				CompletableFuture<Object> o = stepOut;
				stepOut = null;
				o.complete(state(false));
			}
			out.complete(state(false));
		});

		s.route("/step", (p, out) -> {
			int n = p.getInt("frames", 1);
			if (n < 1) throw new BadRequest("frames must be >= 1");
			if (stepOut != null) throw new Conflict("a step is already in progress");
			paused = true;
			stepDt = p.getFloat("dt", fixedDt > 0 ? fixedDt : DEFAULT_STEP_DT);
			stepRemaining = n;
			stepOut = out;
		});

		s.route("/wait", (p, out) -> {
			final int n = Math.max(0, p.getInt("frames", 1));
			if (paused) throw new Conflict("paused: use /step?frames=N or /resume first");
			schedule(n, () -> out.complete(state(false)));
		});

		s.route("/fixeddt", (p, out) -> {
			boolean on = p.getBool("on", true);
			fixedDt = on ? p.getFloat("dt", DEFAULT_STEP_DT) : 0f;
			if (on && fixedDt <= 0) throw new BadRequest("dt must be > 0");
			out.complete(BridgeJson.obj("fixedDt", fixedDt, "on", on));
		});

		s.direct("/log", p -> BridgeLog.read(p.getInt("since", 0), p.getInt("max", 1000)));

		s.direct("/quit", p -> {
			Thread t = new Thread("bridge-quit") {
				@Override
				public void run() {
					try { Thread.sleep(200); } catch (InterruptedException ignored) { }
					if (Gdx.app != null && !glDead()) Gdx.app.exit();
					else System.exit(0);
					// If the render loop does not shut down in time, force it.
					try { Thread.sleep(5000); } catch (InterruptedException ignored) { }
					System.exit(0);
				}
			};
			t.setDaemon(true);
			t.start();
			return BridgeJson.obj("ok", true, "quitting", true);
		});
	}

	private volatile boolean glDead;

	private boolean glDead() {
		return glDead;
	}

	private static List<Object> keyList(int[] keys) {
		List<Object> l = new ArrayList<Object>();
		for (int k : keys) l.add(com.badlogic.gdx.Input.Keys.toString(k));
		return l;
	}
}
