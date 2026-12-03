package com.niz.world.mapgen;


import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.math.MathUtils;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.Pools;
import com.niz.world.blocks.BlockDefinition;
import com.niz.world.blocks.Blocks;
import com.niz.game.entity.EntityFactory;
import com.niz.world.WorldDefinition;
import com.niz.game.action.core.Action;
import com.niz.world.map.Map;
import com.niz.game.system.SpawnSystem;

public class AGenerateEntities extends Action {

	public static final String TAG = "gen ent agent";
	public int x, y, w, h;
	public Map map;
	public WorldDefinition def;
	private int progress;
	private int progressTarget;
	private GridPoint2 pt = new GridPoint2();
	public int z;
	public Array<GridPoint2> mobs = new Array<GridPoint2>();

	@Override
	public void update(float dt) {
		//Gdx.app.log(TAG, "UPDATE SPAWN ENT");
    	int count = 0;
    	int targetMobs = 25;//
    	int mobCount = 0;
    	mobs.clear();
    	boolean done = false;
    	while (count < 10000 && mobCount < targetMobs){
			pt.set(MathUtils.random(map.width-1), MathUtils.random(map.height-AAgentBuildMap.TOP_FREE_SPACE-2));
			if (isValidBlock(map, pt)){
				GridPoint2 n = Pools.obtain(GridPoint2.class);
				n.set(pt);
				mobs.add(n);
				mobCount++;
				//Gdx.app.log(TAG, "UPDATE SPAWN ENT");

				EntityFactory.spawnSpawnMarker(parent.engine, pt.x + .5f, pt.y + .25f, z);
			}
			count++;
		}

		parent.engine.getSystem(SpawnSystem.class).markAllValid();


		//if (++progress >= progressTarget)
			isFinished = true;
	}

	private boolean isValidBlock(Map map, GridPoint2 pt) {

		boolean valid = false;
		int block = map.get(pt.x, pt.y);
		int blockDown = map.get(pt.x, pt.y-1);
		int blockUp = map.get(pt.x, pt.y+1);
		block &= Map.ID_MASK;
		blockDown &= Map.ID_MASK;
		blockUp &= Map.ID_MASK;
		block >>= Map.ID_BITS;
		blockUp >>= Map.ID_BITS;
		blockDown >>= Map.ID_BITS;
		BlockDefinition d = map.defs[blockDown];
		BlockDefinition u = map.defs[blockUp];
		BlockDefinition b = map.defs[block];
		if (block == Blocks.AIR && d.isSolid && blockUp == Blocks.AIR) valid = true;

		return valid;
	}

	@Override
	public void onEnd() {
	}

	@Override
	public void onStart() {
		progress = 0;
		//Gdx.app.log(TAG, "START GENERATE ENTITIES");
	}

}
