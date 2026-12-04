package com.niz.app;

import com.niz.util.Data;

import com.niz.game.item.ItemDefinitions;

import com.badlogic.gdx.ApplicationAdapter;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.files.FileHandle;
import com.badlogic.gdx.utils.Array;
import com.esotericsoftware.kryo.Kryo;
import com.niz.render.SpriteCacheNiz;
public class Main extends ApplicationAdapter {
	private static final String TAG = "Main";
	public static final int ROOMS_VERSION = 1;
	public static final int PPM = 16;
	public static float ar;
	//public static int VIEWPORT_SIZE = 32;//16;
	public static float timeStep = 1f/256f;
	//public static final int TILE_VIEW_MIN = 639;
	//public static final int TILE_VIEW_MAX = 641;
	public static final float PX = 1f/(float)PPM;
	public static final String APP_NAME = "gravboot";
	private Array<GameInstance> games = new Array<GameInstance>();
	//private ClientInstance client;
	//private ServerInstance server;
	public static Prefs prefs;
	public static boolean DEV_WIPE_WORLDS_ON_START = false;
	/**
	 * Whether world jobs (generation, chunk load and save) compute on a background thread. True for the game; the desktop
	 * golden runner turns it off, for deterministic frames. Read when a {@link GameInstance} is created.
	 */
	public static boolean threadedWorldJobs = true;
	/**
	 * Milliseconds every threaded world job waits before it computes. 0 for the game; only a desktop development option
	 * ({@code -Dworld.jobDelayMs}) sets it, to force chunk stalls. Read when a {@link GameInstance} is created.
	 */
	public static long worldJobDelayMs = 0L;
	// Set by the desktop golden runner before each stepped frame.
	public static float goldenFrameDelta = -1f;
	public static float animationDelta() {
		return goldenFrameDelta >= 0f ? goldenFrameDelta : Gdx.graphics.getDeltaTime();
	}
	public static boolean isRelease = !false;;
	@Override
	public void create() {
		if (DEV_WIPE_WORLDS_ON_START){
			Gdx.files.local(Data.FILE_PATH_PREFIX).child(Data.WORLDS_SUBFOLDER_PATH).deleteDirectory();
		}
		
		Gdx.input.setCatchBackKey(true);
		FileHandle prefsFile = Gdx.files.local(Data.FILE_PATH_PREFIX).child("prefs");
		if (prefsFile.exists()){
			//prefsFile.delete();
			//if (true) return;
			Kryo kryo = Data.kryoPool.borrow();
			com.esotericsoftware.kryo.io.Input input = new com.esotericsoftware.kryo.io.Input(100);
			input.setInputStream(prefsFile.read());
			try {
				prefs = kryo.readObject(input, Prefs.class);
			} catch (Exception ex){
				prefsFile.delete();
				prefs = new Prefs();
				
			}
			input.close();
			Data.kryoPool.release(kryo);
		} else {
			prefs = new Prefs();
		}
		Data.init();
		ItemDefinitions.initItemDefs();
		int tcp = 1000, udp = 1000;
		String ip = "127.0.0.1";
		//server = new ServerInstance(tcp, udp);
		//client = new ClientInstance();
		//server.updateThread.start();
		//client.connect(ip, tcp, udp);
		
		//client.updateThread.start();
		
		//GameInstance game = new GameInstance();
		//game.create(true, null, server);
		//games.add(game);
		
		//game = new GameInstance();
		//games.add(game);
		//game.create(false, client, null);
		preProcess();
		GameInstance game = new GameInstance();
		games.add(game);
		game.create(false, true);
		
		
		
		//games.get(0).startGenerating(100);
		
		
	}
//call finishmaskedc block\stone tile finished\diff\tile_ 1088 stonepal2.png 100 100 100
	//call finishmasked block\stone normal finished\normal\tile_ 1088
	
	@Override
	public void resize(int width, int height) {
		for (int i = 0; i < games.size; i++){
			games.get(i).resize(width, height);
		}
	}

	@Override
	public void render() {
		float dt = frameDelta();
		//server.update();
		//client.update();
		for (int i = 0; i < games.size; i++){
			games.get(i).render(dt);
		}
	}

	@Override
	public void pause() {
		for (int i = 0; i < games.size; i++){
			games.get(i).pause();
		}
		//Gdx.app.log(TAG,  "PAUSE");
	}

	@Override
	public void resume() {
		for (int i = 0; i < games.size; i++){
			games.get(i).resume();
		}
	}

	@Override
	public void dispose() {
		for (int i = 0; i < games.size; i++){
			games.get(i).dispose();
		}
	}

	public static void savePrefs() {
		FileHandle prefsFile = Gdx.files.local(Data.FILE_PATH_PREFIX).child("prefs");
		prefsFile.parent().mkdirs();

		Kryo kryo = Data.kryoPool.borrow();
		com.esotericsoftware.kryo.io.Output output = new com.esotericsoftware.kryo.io.Output(100
				);
		
		output.setOutputStream(prefsFile.write(false));
		kryo.writeObject(output, prefs);
		output.close();
		Data.kryoPool.release(kryo);
	}

	
	public void preProcess(){}

	/** Delta handed to each GameInstance per render. Overridable (debug bridge pause/step). */
	protected float frameDelta() {
		return Gdx.graphics.getDeltaTime();
	}

	public Array<GameInstance> getGames() {
		return games;
	}

    
	

	
}
