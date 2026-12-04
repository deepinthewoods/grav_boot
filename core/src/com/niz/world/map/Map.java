package com.niz.world.map;

import java.util.Arrays;

import com.badlogic.ashley.core.Component;
import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.math.Matrix4;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.Bits;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.niz.world.blocks.BlockDefinition;
import com.niz.game.system.MapRenderSystem;

public class Map implements Component, Poolable {
	public static final int ID_MASK = 0x3e00, VARIANT_MASK = 0x01ff,  DATA_MASK = 0xffffc000
			,ID_BITS = 9, VARIANT_BITS = 0, DATA_BITS = 14, TILE_MASK = 0x3FFF;
	private static final String TAG = "Map";;
	public int[] tiles;
	public int[] backTiles, lightTiles;
	public boolean[] dirty;
	public boolean[] physicsDirty;
	public int width, height;
	public Vector2 offset = new Vector2();
	public transient MapSystem mapSystem;
	public boolean isScrolling;
	//public PooledEntity e;
	//public IntArray[] backgroundRuns;
	//public boolean[] dirtyRuns;
	public BlockDefinition[] defs;
	public Entity mapEntity;
	public boolean free = true;
	/** True once this chunk's entities (generated or loaded) are in the engine. Set by the world, cleared on reset. */
	public boolean entitiesReady;
	/** True for surface chunks: the sky lights their upper tiles (see {@link com.niz.render.SpriteCacheNiz}). Set when attached. */
	public boolean skyLit;
	/**
	 * True for a map that is its whole space (the menu box, a dungeon level): the renderer repeats it sideways beyond its
	 * edges. A chunk of a streamed space must not, or every chunk of the row would be drawn over every other.
	 */
	public boolean wrapsRender = true;
	public Bits dirtyPath = new Bits(), dirtyDestroyed = new Bits();
	public boolean duplicateRenderL;
	public boolean duplicateRenderR;
	public Matrix4 renderMatrix = new Matrix4();;
	public Map() {}

    public Map(int width, int height) {
        size(width, height);
    }

    public Map size(int width, int height) {
        if (tiles == null || this.width != width || this.height != height) {
            this.width = width;
            this.height = height;
            tiles = new int[width * height];
            backTiles = new int[width * height];
            dirtyPath = new Bits(width * height);
            dirtyDestroyed = new Bits(width * height);
            dirty = new boolean[(width/MapRenderSystem.RENDER_SIZE)*(height/MapRenderSystem.RENDER_SIZE)];
            physicsDirty = new boolean[height];
            setDirtyAll();
            Arrays.fill(physicsDirty, true);
        }
        return this;
    }

    public int get(int x, int y){
		//x = (x % width + width) % width;
		//y = (y % height + height) % height;
		int lx = x - (int) offset.x;
		int ly = y - (int) offset.y;
		if (lx < 0 || ly < 0 || lx >= width || ly >= height) {
			// Outside this chunk: ask the world. The lookup reads the neighbour's array directly, so it cannot recurse
			// back into this method. A map that is not attached yet has no world to ask.
			return mapSystem == null ? 0 : mapSystem.getBlock(x, y);
		}
		return tiles[ly+lx*width];
	}
	
	/** Writes a tile of the neighbouring chunk. Silently dropped when no chunk is loaded there. */
	private void setSibling(int x, int y, int val, boolean back) {
		if (mapSystem == null) return;
		
		Map map = mapSystem.getMapFor(x, y);
		if (map == null || map == this) return;
		if (back) map.setBG(x, y, val); else map.set(x, y, val);
	}
	
	/**
	 * Tells the path graph that a tile of this map is about to change. Paths only read <b>foreground solidity</b> (the
	 * block id of {@link #tiles}; never {@link #backTiles}, which is why the {@code setBG*} methods do not call this), so
	 * only a change of the id bits counts: variant and data changes leave every path as it was. A map that is not attached
	 * (no {@link #mapSystem}) is rebuilt in full when it attaches.
	 * @param lx local tile column
	 * @param ly local tile row
	 */
	private void markPathDirty(int lx, int ly, int oldValue, int newValue) {
		if (mapSystem == null || ((oldValue ^ newValue) & ID_MASK) == 0) return;
		int wx = lx + (int) offset.x, wy = ly + (int) offset.y;
		mapSystem.markPathDirty(wx, wy, wx, wy);
	}

	public void setLocal(int x, int y, int val) {
		if (x < 0 || y < 0 || x >= width || y >= height) {
			setSibling(x+(int)offset.x,  y+(int)offset.y, val, false);
			return;
		}
		//x = (x % width + width) % width;
		//y = (y % height + height) % height;
		markPathDirty(x, y, tiles[y+x*width], val);
		tiles[y+x*width] = val;
		
		int wx = x / MapRenderSystem.RENDER_SIZE;
		int wy = y / MapRenderSystem.RENDER_SIZE;
		
		if (wx < 0) wx += (width / MapRenderSystem.RENDER_SIZE );
		if (wy < 0) wy += (height / MapRenderSystem.RENDER_SIZE);

		int index = wy + wx*(width / MapRenderSystem.RENDER_SIZE);
		dirty[index] = true;
	}
	
	public void set(int x, int y, int val){
		x -= offset.x;
		y -= offset.y;
		if (x < 0 || y < 0 || x >= width || y >= height) {
			setSibling(x+(int)offset.x,  y+(int)offset.y, val, false);
			return;
		}
		//x = (x % width + width) % width;
		//y = (y % height + height) % height;
		markPathDirty(x, y, tiles[y+x*width], val);
		tiles[y+x*width] = val;
		
		int wx = x / MapRenderSystem.RENDER_SIZE;
		int wy = y / MapRenderSystem.RENDER_SIZE;
		
		if (wx < 0) wx += (width / MapRenderSystem.RENDER_SIZE );
		if (wy < 0) wy += (height / MapRenderSystem.RENDER_SIZE);

		int index = wy + wx*(width / MapRenderSystem.RENDER_SIZE);
		dirty[index] = true;
		//dirtyRuns[x / MapRenderSystem.RENDER_SIZE] = true;
		
		//Gdx.app.log(TAG, "dirty index "+index+" x "+x);ww
	}
	
	public void setBG(int x, int y, int val){
		x -= offset.x;
		y -= offset.y;
		if (x < 0 || y < 0 || x >= width || y >= height) {
			setSibling(x+(int)offset.x,  y+(int)offset.y, val, true);
			return;
		}
		//x = (x % width + width) % width;
		//y = (y % height + height) % height;
		backTiles[y+x*width] = val;
		
		int wx = x / MapRenderSystem.RENDER_SIZE;
		int wy = y / MapRenderSystem.RENDER_SIZE;
		
		if (wx < 0) wx += (width / MapRenderSystem.RENDER_SIZE );
		if (wy < 0) wy += (height / MapRenderSystem.RENDER_SIZE);

		int index = wy + wx*(width / MapRenderSystem.RENDER_SIZE);
		dirty[index] = true;
		//dirtyRuns[x / MapRenderSystem.RENDER_SIZE] = true;
		
		//Gdx.app.log(TAG, "dirty index "+index+" x "+x);ww
	}
	
	public void setBGLocal(int x, int y, int val){
		if (x < 0 || y < 0 || x >= width || y >= height) {
			setSibling(x+(int)offset.x,  y+(int)offset.y, val, true);
			return;
		}
		backTiles[y+x*width] = val;
		
		int wx = x / MapRenderSystem.RENDER_SIZE;
		int wy = y / MapRenderSystem.RENDER_SIZE;
		
		if (wx < 0) wx += (width / MapRenderSystem.RENDER_SIZE );
		if (wy < 0) wy += (height / MapRenderSystem.RENDER_SIZE);

		int index = wy + wx*(width / MapRenderSystem.RENDER_SIZE);
		dirty[index] = true;
		
	}
	
	public boolean isSolid(int b) {
		b &= ID_MASK;
		b >>= ID_BITS;
		if (b != 0)
			return true;
		return false;
	}
	public boolean isSeeThrough(int b) {
		b &= ID_MASK;
		b >>= ID_BITS;
		BlockDefinition def = defs[b];
		return (def.isSeeThrough);
	}

	public void setBit(int x, int y, int bit) {
		x -= offset.x;
		y -= offset.y;
		if (x < 0 || y < 0 || x >= width || y >= height) return;
		//x = (x % width + width) % width;
		//y = (y % height + height) % height;
		int val = tiles[y+x*width];
		int old = val;
		val |= 1<<bit;

		markPathDirty(x, y, old, val);
		tiles[y+x*width] = val;
		int wx = x / MapRenderSystem.RENDER_SIZE;
		int wy = y / MapRenderSystem.RENDER_SIZE;
		
		if (wx < 0) wx += (width / MapRenderSystem.RENDER_SIZE );
		if (wy < 0) wy += (height / MapRenderSystem.RENDER_SIZE);
		
		int index = wy + wx*(width / MapRenderSystem.RENDER_SIZE);
		dirty[index] = true;
	}
	public void setBackgroundBit(int x, int y, int bit) {
		x -= offset.x;
		y -= offset.y;
		if (x < 0 || y < 0 || x >= width || y >= height) return;
		//x = (x % width + width) % width;
		//y = (y % height + height) % height;
		int val = backTiles[y+x*width];
		val |= 1<<bit;
		if (backTiles[y+x*width] != val){
			backTiles[y+x*width] = val;
			
			int wx = x / MapRenderSystem.RENDER_SIZE;
			int wy = y / MapRenderSystem.RENDER_SIZE;
			
			if (wx < 0) wx += (width / MapRenderSystem.RENDER_SIZE );
			if (wy < 0) wy += (height / MapRenderSystem.RENDER_SIZE);
			//Gdx.app.log(TAG, "dirty index "+(x/width+(y/width)*(width>>MapRenderSystem.BITS)));
			
			int index = wy + wx*(width / MapRenderSystem.RENDER_SIZE);
			dirty[index] = true;
		}
		//dirtyRuns[wx / MapRenderSystem.RENDER_SIZE] = true;
	}
	public int getBackground(int x, int y) {
		x -= offset.x;
		y -= offset.y;
		if (x < 0 || y < 0 || x >= width || y >= height) return 0;
		//x = (x % width + width) % width;
		//y = (y % height + height) % height;
		return backTiles[y+x*width];
	}
	public void setBackgroundBitsSquare(int x0, int y0, int x1, int y1, int bit) {
		
	
			for (int x = x0; x <= x1; x++)
				for (int y = y0; y <= y1; y++){
					setBackgroundBit(x,y,bit);
				}
			
		
		
		
	}

	/*public void makeRuns(int p, OverworldSystem overworld) {
		dirtyRuns[p] = false;
		//Gdx.app.log(TAG, "runs " + (p*MapRenderSystem.RENDER_SIZE+offset.x) + " to " + (p*MapRenderSystem.RENDER_SIZE+offset.x + MapRenderSystem.RENDER_SIZE));
		for (int dx = 0; dx < MapRenderSystem.RENDER_SIZE; dx++){
			int x = dx + p*MapRenderSystem.RENDER_SIZE;
			int wx = (int) (x + offset.x);
			IntArray arr = backgroundRuns[x];
			arr.clear();
			int h = (int) (height + offset.y);
			int y = (int) overworld.getHeight(wx);
			int run = 1, val = get(x, y), valr = get(x+1, y);
			y++;
			if (isSeeThrough(val) || isSeeThrough(valr)) val = 1; else val = 0;
			boolean didSomething = false;
			
			for (; y <= h; y++){
				didSomething = true;
				int cval = get(x, y);
				int cvalr = get(x+1, y);
				if (isSeeThrough(cval) || isSeeThrough(cvalr)) cval = 1; else cval = 0;
				if (cval == val)
					run++;
				else {
					
					//if (val == 1 && run < 7)Gdx.app.log(TAG, "runx "+x + ","+y+"  "+run + " v:"+val);
					arr.add(run);
					arr.add(val);
					run = 1;
					val = cval;
				}
			}
			if (didSomething){
				//if (val == 1 && run < 7) Gdx.app.log(TAG, "drunx "+x + ","+y+"  "+run + " v:"+val);
				arr.add(run);
				arr.add(val);
			}
			//Gdx.app.log(TAG, "end run "+x + ","+y+"  "+run);
		}
		
	}*/
	
	@Override
	public void reset(){
		offset.setZero();
        mapEntity = null;
        mapSystem = null;
        defs = null;
        isScrolling = duplicateRenderL = duplicateRenderR = false;
        free = true;
        entitiesReady = false;
        skyLit = false;
        wrapsRender = true;
        renderMatrix.idt();
        dirtyDestroyed.clear();
        dirtyPath.clear();
        if (tiles != null) {
            Arrays.fill(tiles, 0);
            Arrays.fill(backTiles, 0);
            Arrays.fill(physicsDirty, true);
            setDirtyAll();
        }
        lightTiles = null;
	}


	public void setDirtyAll() {
		for (int i = 0; i < dirty.length; i++)dirty[i] = true;
	}

	/**
	 * Marks the whole chunk for rendering, physics and path rebuilding. For code that fills {@link #tiles} and
	 * {@link #backTiles} directly (loading), which bypasses the per-tile dirtying of {@link #set}.
	 */
	public void markAllDirty() {
		setDirtyAll();
		Arrays.fill(physicsDirty, true);
		for (int i = 0, n = width * height; i < n; i++) dirtyPath.set(i);
	}
}
