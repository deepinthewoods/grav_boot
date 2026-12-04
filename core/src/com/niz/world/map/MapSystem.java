package com.niz.world.map;

import com.niz.game.system.MapRenderSystem;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntityListener;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.graphics.OrthographicCamera;
import com.niz.game.pathfinding.PathReach;
import com.niz.world.blocks.BlockDefinition;
import com.niz.world.blocks.LavaBlockDef;
import com.niz.world.blocks.LiquidSlopeBlockDef;
import com.niz.world.blocks.SlopeBlockDefinition;
import com.niz.world.blocks.WaterBlockDef;

public class MapSystem extends EntitySystem implements EntityListener {
	private static final String TAG = "map system";

	
	public MapRenderSystem mapRenderSys;
	public OrthographicCamera mapCamera;
	
	public static BlockDefinition[] defs;

	private ImmutableArray<Entity> entities;

	private ComponentMapper<Map> mapM;
	private Family family;

	OverworldSystem overworld;

	/** How far a block edit reaches into the path graph; set from the jump tables by {@code PathfindingUpdateSystem}. */
	public final PathReach pathReach = new PathReach();
	//public WorldDefinition worldDef = new WorldDefinition();
	
	public MapSystem(){
		defs = new BlockDefinition[16];
		makeBlockDefs(defs);
	}
	
	
	
	private void makeBlockDefs(BlockDefinition[] defs) {
		defs[0] = new BlockDefinition(){
			
			
			@Override
			public void randomUpdate(Map map, int x, int y, int b) {
			}
			
			
			
		};
		defs[0].isSeeThrough = true;
		defs[0].isSolid = false;
		
		defs[1] = new BlockDefinition(){

			@Override
			public void randomUpdate(Map map, int x, int y, int b) {
			}
			
		};
		defs[2] = new BlockDefinition(){

			@Override
			public void randomUpdate(Map map, int x, int y, int b) {
			}
			
		};
		defs[2].particleItemID = 108;
		defs[2].particleCount = 256;
		defs[2].breaksWithBigPieces = true;
		
		defs[3] = new BlockDefinition(){

			@Override
			public void randomUpdate(Map map, int x, int y, int b) {
			}
			
		};
		
		
		defs[4] = new SlopeBlockDefinition();
		
		defs[5] = new WaterBlockDef();
		defs[6] = new LavaBlockDef();
		
		defs[9] = new LiquidSlopeBlockDef();
		
		
	}
	@Override
	public void addedToEngine(Engine engine) {
		//world = engine.getSystem(PhysicsSystem.class).world;
		family = Family.one(Map.class).get();
		entities = engine.getEntitiesFor(family);
		mapM = ComponentMapper.getFor(Map.class);
		engine.addEntityListener(family, this);
	}
	@Override
	public void removedFromEngine(Engine engine) {
		// TODO Auto-generated method stub
		super.removedFromEngine(engine);
	}
	@Override
	public void update(float deltaTime) {
		//Gdx.app.log(TAG, "updat3");
		for (int i = 0; i < entities.size(); i++){
			Entity e = entities.get(i);
			Map map = mapM.get(e);
			for (int ind = 0; ind < map.physicsDirty.length; ind++){
				if (map.physicsDirty[ind]){
					//Gdx.app.log(TAG, "dirty"+i);
					map.physicsDirty[ind] = false;
					//destroyBodiesForRow(i);
					//createBodiesForRow(i);
				}
			}
			
		}

	}



	public Map getMapFor(int x, int y) {
		
		return overworld.getMapFor(x, y);
	}

	/** Sky light reaching a tile of the active space, 0..{@link OverworldSystem#SKY_LEVELS}; see {@link OverworldSystem#skyLevel}. */
	public int skyLevel(Map map, int x, int y) {
		return overworld == null ? 0 : overworld.skyLevel(map, x, y);
	}

	/** Block at a world tile in the active space; the space's outside block when no chunk is loaded there. */
	public int getBlock(int x, int y) {
		return overworld == null ? 0 : overworld.getBlock(x, y);
	}



	/**
	 * Marks the path nodes that read the world rectangle {@code [x0, x1] x [y0, y1]} (inclusive, the blocks that changed)
	 * for rebuilding, on whichever loaded maps they are in: every node within the jump reach of a changed block, see
	 * {@link PathReach}. Maps that are not loaded need nothing, they rebuild everything when they attach.
	 */
	public void markPathDirty(int x0, int y0, int x1, int y1) {
		int nx0 = x0 - pathReach.x, nx1 = x1 + pathReach.x, ny0 = y0 - pathReach.up, ny1 = y1 + pathReach.down;
		for (int i = 0; i < entities.size(); i++) {
			Map map = mapM.get(entities.get(i));
			int ox = (int) map.offset.x, oy = (int) map.offset.y;
			int ax0 = Math.max(nx0, ox), ax1 = Math.min(nx1, ox + map.width - 1);
			int ay0 = Math.max(ny0, oy), ay1 = Math.min(ny1, oy + map.height - 1);
			if (ax0 > ax1 || ay0 > ay1) continue;
			for (int y = ay0; y <= ay1; y++) {
				int row = (y - oy) * map.width - ox;
				for (int x = ax0; x <= ax1; x++) map.dirtyPath.set(row + x);
			}
		}
	}

	@Override
	public void entityAdded(Entity e) {
		mapM.get(e).defs = defs;
		
	}



	@Override
	public void entityRemoved(Entity entity) {
		// TODO Auto-generated method stub
		
	}



	public static BlockDefinition getDef(int other) {
		
		return defs[((other & Map.ID_MASK ) >> Map.ID_BITS)];
	}



	
	
	
}
