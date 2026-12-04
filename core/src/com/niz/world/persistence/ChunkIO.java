package com.niz.world.persistence;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.List;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.esotericsoftware.kryo.Kryo;
import com.esotericsoftware.kryo.io.Input;
import com.esotericsoftware.kryo.io.Output;
import com.niz.game.component.Player;
import com.niz.game.component.TransientComponent;
import com.niz.game.entity.EntityRestorer;
import com.niz.util.Data;
import com.niz.world.map.Map;

/**
 * Chunk file formats and the only code that reads or writes them. Everything here is synchronous. {@link #isValidMapFile},
 * {@link #writeMap}, {@link #readMap}, {@link #writeEntities}, {@link #writeEntity} and {@link #readEntityBytes} touch
 * no engine state and may run on the world-job thread (given objects nobody else uses; the Kryo instances come from the
 * thread-safe {@code Data.kryoPool}). {@link #readEntities} creates pooled entities: main thread only.
 *
 * <p>{@code .map}: header (magic int, version int, width int, height int), then {@code tiles}, then {@code backTiles},
 * all ints, in array order. {@code .ent}: an int record count, then one record per entity as written by
 * {@link #writeEntity}.
 *
 * <p>Every write goes to {@code <file>.tmp} first and is then moved over the real file, so a crash never leaves a
 * half-written chunk.
 */
public final class ChunkIO {
	public static final int MAP_MAGIC = 0x4d415031; // "MAP1"
	public static final int MAP_VERSION = 1;
	public static final int MAP_HEADER_BYTES = 16;
	private static final String TAG = "chunk io";

	private static final ComponentMapper<Player> playerM = ComponentMapper.getFor(Player.class);
	private static final ComponentMapper<TransientComponent> transientM = ComponentMapper.getFor(TransientComponent.class);

	private ChunkIO() {}

	/**
	 * Resolves this class's component mappers. Ashley registers component types in a plain static map, so the first
	 * use must be on the main thread, before a job on the world-job thread reads them. Cheap and idempotent.
	 */
	public static void init() {
		// Calling this runs the class's static initialisers.
	}

	private static FileHandle tempFor(FileHandle file) {
		return file.sibling(file.name() + ".tmp");
	}

	/**
	 * True when {@code file} exists and is a map file for a {@code width x height} chunk: right header and exact length.
	 * A file that exists but is not valid (a different chunk size, an old format, truncation) is logged as an error and
	 * reported invalid, so the caller regenerates the chunk.
	 */
	public static boolean isValidMapFile(FileHandle file, int width, int height) {
		if (!file.exists()) return false;
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(file.read(), MAP_HEADER_BYTES))) {
			String problem = checkHeader(in, width, height);
			long expected = MAP_HEADER_BYTES + 8L * width * height;
			if (problem == null && file.length() != expected) problem = "length " + file.length() + ", expected " + expected;
			if (problem == null) return true;
			Gdx.app.error(TAG, "Ignoring map file " + file.path() + ": " + problem);
		} catch (IOException e) {
			Gdx.app.error(TAG, "Ignoring unreadable map file " + file.path() + ": " + e);
		}
		return false;
	}

	private static String checkHeader(DataInputStream in, int width, int height) throws IOException {
		int magic = in.readInt(), version = in.readInt(), w = in.readInt(), h = in.readInt();
		if (magic != MAP_MAGIC) return "bad magic " + Integer.toHexString(magic);
		if (version != MAP_VERSION) return "version " + version + ", expected " + MAP_VERSION;
		if (w != width || h != height) return "size " + w + "x" + h + ", expected " + width + "x" + height;
		return null;
	}

	public static void writeMap(FileHandle file, Map map) throws IOException {
		FileHandle temp = tempFor(file);
		try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(temp.write(false), 1 << 16))) {
			out.writeInt(MAP_MAGIC);
			out.writeInt(MAP_VERSION);
			out.writeInt(map.width);
			out.writeInt(map.height);
			for (int i = 0; i < map.tiles.length; i++) out.writeInt(map.tiles[i]);
			for (int i = 0; i < map.backTiles.length; i++) out.writeInt(map.backTiles[i]);
		}
		temp.moveTo(file);
	}

	/**
	 * Reads a map file into {@code map} (already sized) and marks every tile dirty for rendering, physics and paths,
	 * since the arrays are written directly.
	 * @throws IOException when the file is invalid or unreadable
	 */
	public static void readMap(FileHandle file, Map map) throws IOException {
		try (DataInputStream in = new DataInputStream(new BufferedInputStream(file.read(), 1 << 16))) {
			String problem = checkHeader(in, map.width, map.height);
			if (problem != null) throw new IOException("map file " + file.path() + ": " + problem);
			for (int i = 0; i < map.tiles.length; i++) map.tiles[i] = in.readInt();
			for (int i = 0; i < map.backTiles.length; i++) map.backTiles[i] = in.readInt();
		}
		map.markAllDirty();
	}

	/**
	 * Writes every non-player, non-transient entity of {@code entities}. The entities are only read, never detached or
	 * freed. An entity that cannot be serialized is logged and skipped instead of losing the whole chunk.
	 */
	public static void writeEntities(FileHandle file, Array<? extends Entity> entities) throws IOException {
		List<String> problems = new java.util.ArrayList<String>();
		try {
			writeEntities(file, entities, problems);
		} finally {
			for (int i = 0; i < problems.size(); i++) Gdx.app.error(TAG, problems.get(i));
		}
	}

	/** As {@link #writeEntities(FileHandle, Array)}, but collects the problems instead of logging them (for worker threads). */
	public static void writeEntities(FileHandle file, Array<? extends Entity> entities, List<String> problems)
			throws IOException {
		Kryo kryo = Data.kryoPool.borrow();
		Output body = new Output(4096, -1), record = new Output(256, -1);
		int count = 0;
		try {
			for (int i = 0; i < entities.size; i++) {
				Entity e = entities.get(i);
				if (playerM.get(e) != null || transientM.get(e) != null) continue;
				record.clear();
				try {
					writeEntity((PooledEntity) e, record, kryo);
				} catch (RuntimeException ex) {
					kryo.reset();
					problems.add("Not saving entity " + e.getId() + " (" + file.path() + "): " + ex);
					continue;
				}
				body.writeBytes(record.getBuffer(), 0, record.position());
				count++;
			}
		} finally {
			Data.kryoPool.release(kryo);
		}
		FileHandle temp = tempFor(file);
		try (Output out = new Output(temp.write(false))) {
			out.writeInt(count);
			out.writeBytes(body.getBuffer(), 0, body.position());
		}
		temp.moveTo(file);
	}

	/** One entity record: id, component count, then each component. Transient entities write nothing. */
	public static void writeEntity(PooledEntity e, Output output, Kryo kryo) {
		if (transientM.get(e) == null) {
			ImmutableArray<Component> components = e.getComponents();
			int size = components.size();

			output.writeLong(e.getId());
			output.writeInt(size);
			for (int i = 0; i < size; i++) {
				Component c = components.get(i);
				kryo.writeClassAndObject(output, c);
			}
		}
	}

	/**
	 * The raw bytes of an {@code .ent} file for {@link #readEntities(byte[], String, EngineNiz, Array)}, or null when the
	 * chunk has none (a missing file means no entities). Safe on the world-job thread.
	 */
	public static byte[] readEntityBytes(FileHandle file) {
		return file.exists() ? file.readBytes() : null;
	}

	/**
	 * Restores the entities of an {@code .ent} file into {@code out}, detached from the engine. A missing file means the
	 * chunk has no entities. A damaged file is logged and yields the entities read before the damage.
	 */
	public static void readEntities(FileHandle file, EngineNiz engine, Array<PooledEntity> out) {
		readEntities(readEntityBytes(file), file.path(), engine, out);
	}

	/** As {@link #readEntities(FileHandle, EngineNiz, Array)} from bytes read earlier ({@code null}: no entities). Main thread. */
	public static void readEntities(byte[] data, String name, EngineNiz engine, Array<PooledEntity> out) {
		if (data == null) return;
		Kryo kryo = Data.kryoPool.borrow();
		try (Input input = new Input(new ByteArrayInputStream(data))) {
			int count = input.readInt();
			for (int i = 0; i < count; i++) out.add(EntityRestorer.read(input, kryo, engine));
		} catch (RuntimeException e) {
			kryo.reset();
			Gdx.app.error(TAG, "Damaged entity file " + name + ", restored " + out.size + " entities: " + e);
		} finally {
			Data.kryoPool.release(kryo);
		}
	}
}
