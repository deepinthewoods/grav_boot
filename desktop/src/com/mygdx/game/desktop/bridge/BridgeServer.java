package com.mygdx.game.desktop.bridge;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** HTTP plumbing: parses requests, hands GL-thread commands to a queue drained by the render hook, writes JSON. */
final class BridgeServer {
	/** Thrown for malformed requests (HTTP 400). */
	static final class BadRequest extends RuntimeException {
		BadRequest(String msg) { super(msg); }
	}

	/** Thrown when a request conflicts with current state (HTTP 409). */
	static final class Conflict extends RuntimeException {
		Conflict(String msg) { super(msg); }
	}

	static final class Params {
		final Map<String, String> m;

		Params(Map<String, String> m) { this.m = m; }

		boolean has(String k) { return m.containsKey(k); }
		String get(String k) { return m.get(k); }

		String req(String k) {
			String v = m.get(k);
			if (v == null) throw new BadRequest("missing parameter '" + k + "'");
			return v;
		}

		int getInt(String k, int def) {
			String v = m.get(k);
			if (v == null || v.isEmpty()) return def;
			try { return (int) Math.round(Double.parseDouble(v)); } catch (NumberFormatException e) { throw new BadRequest("parameter '" + k + "' is not a number: " + v); }
		}

		int reqInt(String k) { req(k); return getInt(k, 0); }

		float getFloat(String k, float def) {
			String v = m.get(k);
			if (v == null || v.isEmpty()) return def;
			try { return Float.parseFloat(v); } catch (NumberFormatException e) { throw new BadRequest("parameter '" + k + "' is not a number: " + v); }
		}

		boolean getBool(String k, boolean def) {
			String v = m.get(k);
			if (v == null) return def;
			v = v.toLowerCase();
			return v.equals("1") || v.equals("true") || v.equals("yes") || v.equals("on") || v.isEmpty();
		}
	}

	/** Runs on the GL thread inside the render hook; completes {@code out} now or later (e.g. after N frames). */
	interface Handler {
		void handle(Params p, CompletableFuture<Object> out) throws Exception;
	}

	/** Runs directly on the HTTP thread (works even when the GL thread is stuck or dead). */
	interface Direct {
		Object handle(Params p) throws Exception;
	}

	private static final class Pending {
		final Handler handler;
		final Params params;
		final CompletableFuture<Object> out;

		Pending(Handler h, Params p, CompletableFuture<Object> out) {
			this.handler = h;
			this.params = p;
			this.out = out;
		}
	}

	private final Map<String, Handler> glRoutes = new ConcurrentHashMap<String, Handler>();
	private final Map<String, Direct> directRoutes = new ConcurrentHashMap<String, Direct>();
	private final ConcurrentLinkedQueue<Pending> queue = new ConcurrentLinkedQueue<Pending>();
	private volatile String deadReason;
	private HttpServer server;
	private int port;

	void route(String path, Handler h) { glRoutes.put(path, h); }

	void direct(String path, Direct d) { directRoutes.put(path, d); }

	int port() { return port; }

	void start(int port) throws IOException {
		this.port = port;
		server = HttpServer.create(new InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), 0);
		server.createContext("/", new HttpHandler() {
			@Override
			public void handle(HttpExchange ex) throws IOException {
				BridgeServer.this.handle(ex);
			}
		});
		server.setExecutor(Executors.newCachedThreadPool(new ThreadFactory() {
			private int n;

			@Override
			public Thread newThread(Runnable r) {
				Thread t = new Thread(r, "bridge-http-" + (n++));
				t.setDaemon(true);
				return t;
			}
		}));
		server.start();
	}

	void stop() {
		if (server != null) server.stop(0);
	}

	/** Runs queued commands. Called on the GL thread at the start of every render. */
	void drain() {
		Pending p;
		while ((p = queue.poll()) != null) {
			if (p.out.isDone()) continue; // HTTP request already timed out
			try {
				p.handler.handle(p.params, p.out);
			} catch (Throwable t) {
				p.out.completeExceptionally(t);
			}
		}
	}

	/** Marks the GL thread as dead; fails queued commands and makes new GL-thread requests fail fast. */
	void markDead(String reason) {
		deadReason = reason;
		Pending p;
		while ((p = queue.poll()) != null) p.out.completeExceptionally(new IllegalStateException(reason));
	}

	private void handle(HttpExchange ex) throws IOException {
		int status = 200;
		Object body;
		try {
			String path = ex.getRequestURI().getPath();
			if (path.length() > 1 && path.endsWith("/")) path = path.substring(0, path.length() - 1);
			Params params = new Params(parseQuery(ex.getRequestURI().getRawQuery()));
			Direct d = directRoutes.get(path);
			Handler h = glRoutes.get(path);
			if (d != null) {
				body = d.handle(params);
			} else if (h != null) {
				if (deadReason != null) throw new IllegalStateException(deadReason);
				CompletableFuture<Object> out = new CompletableFuture<Object>();
				queue.add(new Pending(h, params, out));
				long timeoutMs = params.has("timeout") ? params.getInt("timeout", 30000) : 30000L + Math.max(0, params.getInt("frames", 0)) * 100L;
				try {
					body = out.get(timeoutMs, TimeUnit.MILLISECONDS);
				} catch (TimeoutException e) {
					out.cancel(false);
					status = 504;
					body = BridgeJson.obj("error", "timed out after " + timeoutMs + "ms waiting for the GL thread (is the game paused or hung?)");
				}
			} else {
				status = 404;
				java.util.List<String> all = new java.util.ArrayList<String>(glRoutes.keySet());
				all.addAll(directRoutes.keySet());
				java.util.Collections.sort(all);
				body = BridgeJson.obj("error", "unknown endpoint " + path, "endpoints", all);
			}
		} catch (ExecutionException e) {
			Throwable c = e.getCause() != null ? e.getCause() : e;
			status = statusFor(c);
			body = BridgeJson.obj("error", String.valueOf(c.getMessage() != null ? c.getMessage() : c.toString()));
		} catch (Throwable t) {
			status = statusFor(t);
			body = BridgeJson.obj("error", String.valueOf(t.getMessage() != null ? t.getMessage() : t.toString()));
		}
		byte[] bytes = BridgeJson.stringify(body).getBytes(StandardCharsets.UTF_8);
		ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
		ex.sendResponseHeaders(status, bytes.length);
		OutputStream os = ex.getResponseBody();
		os.write(bytes);
		os.close();
	}

	private static int statusFor(Throwable t) {
		if (t instanceof BadRequest || t instanceof IllegalArgumentException) return 400;
		if (t instanceof Conflict) return 409;
		if (t instanceof IllegalStateException) return 503;
		return 500;
	}

	private static Map<String, String> parseQuery(String raw) {
		Map<String, String> m = new HashMap<String, String>();
		if (raw == null || raw.isEmpty()) return m;
		for (String kv : raw.split("&")) {
			if (kv.isEmpty()) continue;
			int i = kv.indexOf('=');
			String k = i < 0 ? kv : kv.substring(0, i);
			String v = i < 0 ? "" : kv.substring(i + 1);
			try {
				m.put(URLDecoder.decode(k, "UTF-8"), URLDecoder.decode(v, "UTF-8"));
			} catch (java.io.UnsupportedEncodingException e) {
				throw new BadRequest("bad query encoding");
			}
		}
		return m;
	}
}
