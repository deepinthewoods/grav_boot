package com.mygdx.game.desktop.bridge;

import com.badlogic.gdx.ApplicationLogger;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.OutputStreamWriter;
import java.io.PrintStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Captures game output into a ring buffer (served by /log) and build/bridge/game.log.
 * Sources: Gdx.app logger wrapper (structured tag/level), System.out / System.err tee, uncaught exceptions.
 */
final class BridgeLog {
	private static final int MAX_LINES = 5000;

	private static final Object lock = new Object();
	private static final ArrayDeque<Object[]> lines = new ArrayDeque<Object[]>(); // {seq, tMs, level, text}
	private static long seq = 0;
	private static long startMs = System.currentTimeMillis();
	private static Writer file;
	/** Set while the ApplicationLogger wrapper is delegating, so the stdout tee does not record the same line twice. */
	private static final ThreadLocal<Boolean> inLogger = new ThreadLocal<Boolean>();

	private BridgeLog() {}

	static void install(File outDir) {
		try {
			outDir.mkdirs();
			file = new OutputStreamWriter(new FileOutputStream(new File(outDir, "game.log"), false), StandardCharsets.UTF_8);
		} catch (IOException e) {
			e.printStackTrace();
		}
		PrintStream origOut = System.out, origErr = System.err;
		System.setOut(new PrintStream(new Tee(origOut, "out"), true));
		System.setErr(new PrintStream(new Tee(origErr, "err"), true));

		final Thread.UncaughtExceptionHandler prev = Thread.getDefaultUncaughtExceptionHandler();
		Thread.setDefaultUncaughtExceptionHandler(new Thread.UncaughtExceptionHandler() {
			@Override
			public void uncaughtException(Thread t, Throwable e) {
				add("fatal", "Uncaught exception in thread " + t.getName() + ": " + stack(e));
				DebugBridge bridge = DebugBridge.instance;
				if (bridge != null && t.getName().startsWith("LWJGL")) bridge.onGlThreadDied(e);
				if (prev != null) prev.uncaughtException(t, e);
			}
		});
	}

	/** Wraps an existing ApplicationLogger so structured Gdx.app.log/error/debug calls are recorded. */
	static ApplicationLogger wrap(final ApplicationLogger inner) {
		return new ApplicationLogger() {
			private void rec(String level, String tag, String msg, Throwable t) {
				add(level, "[" + tag + "] " + msg + (t != null ? "\n" + stack(t) : ""));
			}

			@Override public void log(String tag, String message) { rec("log", tag, message, null); run(inner, 0, tag, message, null); }
			@Override public void log(String tag, String message, Throwable e) { rec("log", tag, message, e); run(inner, 0, tag, message, e); }
			@Override public void error(String tag, String message) { rec("error", tag, message, null); run(inner, 1, tag, message, null); }
			@Override public void error(String tag, String message, Throwable e) { rec("error", tag, message, e); run(inner, 1, tag, message, e); }
			@Override public void debug(String tag, String message) { rec("debug", tag, message, null); run(inner, 2, tag, message, null); }
			@Override public void debug(String tag, String message, Throwable e) { rec("debug", tag, message, e); run(inner, 2, tag, message, e); }
		};
	}

	private static void run(ApplicationLogger inner, int kind, String tag, String msg, Throwable e) {
		inLogger.set(Boolean.TRUE);
		try {
			if (inner == null) return;
			switch (kind) {
			case 0: if (e == null) inner.log(tag, msg); else inner.log(tag, msg, e); break;
			case 1: if (e == null) inner.error(tag, msg); else inner.error(tag, msg, e); break;
			default: if (e == null) inner.debug(tag, msg); else inner.debug(tag, msg, e); break;
			}
		} finally {
			inLogger.set(null);
		}
	}

	static String stack(Throwable t) {
		java.io.StringWriter sw = new java.io.StringWriter();
		t.printStackTrace(new java.io.PrintWriter(sw));
		return sw.toString().trim();
	}

	static void add(String level, String text) {
		synchronized (lock) {
			seq++;
			long t = System.currentTimeMillis() - startMs;
			lines.addLast(new Object[] {seq, t, level, text});
			while (lines.size() > MAX_LINES) lines.removeFirst();
			if (file != null) {
				try {
					file.write(String.format("%8d [%s] %s%n", t, level, text));
					file.flush();
				} catch (IOException ignored) {
				}
			}
		}
	}

	/** Lines with seq greater than {@code since}. */
	static Map<String, Object> read(long since, int max) {
		List<Object> out = new ArrayList<Object>();
		long last = since;
		synchronized (lock) {
			for (Object[] l : lines) {
				long s = (Long) l[0];
				if (s <= since) continue;
				if (out.size() >= max) break;
				out.add(BridgeJson.obj("seq", s, "t", l[1], "level", l[2], "text", l[3]));
				last = s;
			}
			if (out.isEmpty()) last = Math.max(since, seq);
		}
		return BridgeJson.obj("lines", out, "last", last, "count", out.size());
	}

	/** Passes bytes through to the original stream and records complete lines. */
	private static final class Tee extends OutputStream {
		private final PrintStream orig;
		private final String level;
		private final ByteArrayOutputStream buf = new ByteArrayOutputStream();

		Tee(PrintStream orig, String level) {
			this.orig = orig;
			this.level = level;
		}

		@Override
		public synchronized void write(int b) {
			orig.write(b);
			if (b == '\n') flushLine();
			else if (b != '\r') buf.write(b);
		}

		@Override
		public synchronized void write(byte[] b, int off, int len) {
			orig.write(b, off, len);
			for (int i = off; i < off + len; i++) {
				if (b[i] == '\n') flushLine();
				else if (b[i] != '\r') buf.write(b[i]);
			}
		}

		@Override
		public void flush() {
			orig.flush();
		}

		private void flushLine() {
			String s = new String(buf.toByteArray(), StandardCharsets.UTF_8);
			buf.reset();
			if (inLogger.get() == null) add(level, s);
		}
	}
}
