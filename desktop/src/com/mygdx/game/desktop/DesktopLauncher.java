package com.mygdx.game.desktop;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.backends.lwjgl.LwjglApplication;
import com.badlogic.gdx.backends.lwjgl.LwjglApplicationConfiguration;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.math.RandomXS128;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.tools.texturepacker.TexturePacker;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.mygdx.game.desktop.bridge.DebugBridge;
import com.niz.app.Main;

public class DesktopLauncher {
	public static final String BLOCKS_FOLDER = "C:\\Users\\Niall\\_grav_sprites\\blocks";
	public static final String ANDROID_FOLDER = "C:\\Users\\Niall\\_gravboot";
	public static void main (String[] arg) {

		pack();

		LwjglApplicationConfiguration config = new LwjglApplicationConfiguration();
		config.width = 1200;
		config.height = 600;
		final boolean golden = Boolean.getBoolean("golden");
		if (golden) {
			config.width = Integer.getInteger("golden.width", 1200);
			config.height = Integer.getInteger("golden.height", 600);
			config.resizable = false;
		}
		config.vSyncEnabled = false;
		config.useGL30 = true;
		config.title = "Grav Boot";
		// Debug bridge (screenshots / UI dump / input injection over localhost HTTP): enabled with -Dbridge=true
		final boolean bridgeEnabled = Boolean.getBoolean("bridge");
		if (bridgeEnabled){
			// keep rendering when the window is unfocused or in the background (this libGDX version has no pauseWhenBackground flag)
			config.foregroundFPS = 60;
			config.backgroundFPS = 60;
		}
		new LwjglApplication(new Main(){
			private DebugBridge bridge;

			@Override
			public void create() {
				if (golden) MathUtils.random = new GoldenRandom();
				// World jobs run inline, one per frame, so that frames are deterministic. -Dworld.sync=true does the same
				// outside golden runs (to compare frame times).
				if (golden || Boolean.getBoolean("world.sync")) Main.threadedWorldJobs = false;
				// Development only: slow every threaded world job down, to provoke chunk stalls.
				Main.worldJobDelayMs = Long.getLong("world.jobDelayMs", 0L);
				if (bridgeEnabled) bridge = DebugBridge.install(this);
				super.create();
			}

			@Override
			public void render() {
				if (bridge == null){
					super.render();
					return;
				}
				bridge.beforeRender();
				if (golden) Main.goldenFrameDelta = bridge.frameDelta();
				long start = System.nanoTime();
				if (!golden || bridge.frameDelta() > 0f) super.render();
				bridge.recordRenderCost(System.nanoTime() - start);
				bridge.afterRender();
			}

			@Override
			protected float frameDelta() {
				return bridge == null ? super.frameDelta() : bridge.frameDelta();
			}

			@Override
			public void dispose() {
				super.dispose();
				if (bridge != null) bridge.dispose();
			}

			@Override
			public void preProcess() {
				//run reduceNormalTextures.bat before doing this


//				TextureRepacker.process("player", "player2quantized");
//				TextureRepacker.process("tiles", "tiles2quantized");

			}
		}, config);
	}

	// libGDX 1.9.9 cuckoo collections draw random(2) in push(). With identity
	// keys, the number of evictions varies by JVM. Keep those draws off the game stream.
	private static class GoldenRandom extends RandomXS128 {
		private final RandomXS128 evictions = new RandomXS128(1L);

		GoldenRandom() {
			super(12345L);
		}

		@Override
		public int nextInt(int bound) {
			if (bound == 3) {
				for (StackTraceElement caller : Thread.currentThread().getStackTrace()) {
					if ("push".equals(caller.getMethodName()) && caller.getClassName().startsWith("com.badlogic.gdx.utils."))
						return evictions.nextInt(bound);
				}
			}
			return super.nextInt(bound);
		}
	}

	private static void pack(){
//		TexturePacker.process(BLOCKS_FOLDER + "\\finishedplayer", ANDROID_FOLDER + "\\android\\assets", "player");
//		TexturePacker.process(BLOCKS_FOLDER + "\\finished", ANDROID_FOLDER + "\\android\\assets", "tiles");

//		try {
//			Runtime.getRuntime().exec("reduceNormalColors.bat");
//		} catch (Exception ex){
//			throw new GdxRuntimeException("ex " + ex);
//		}


	}
}
