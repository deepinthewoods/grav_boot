package com.niz.world.mapgen;

import com.badlogic.gdx.math.GridPoint2;
import com.badlogic.gdx.utils.Array;
import com.badlogic.gdx.utils.IntMap;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.niz.world.room.Dist;
import com.niz.world.room.Room;

public class RoomEntry implements Poolable{

	public Room room;
	public boolean[] exitsUsed = new boolean[4], teleportOut = new boolean[4];
	public GridPoint2 offset = new GridPoint2();
	public RoomEntry[] next = new RoomEntry[4];;
	public IntMap<Dist> filters = new IntMap<Dist>();
	public int getBlock(int x, int y) {
		return 0;
	}
	public int stepsFromMainPath = 0;
	@Override
	public void reset() {
		for (int i = 0; i < exitsUsed.length; i++){
			exitsUsed[i] = false;	
			teleportOut[i] = false;
		}
		for (int i = 0; i < next.length; i++){
			next[i] = null;
		}
		filters.clear();
		stepsFromMainPath = 0;
	}
	public int getNextUnusedUnFilteredExitIndex() {
		for (int i = 0; i < room.exit.size; i++){
			if (!exitsUsed[i] && room.exitFilters.get(i).size == 0)
				return i;
		}
		return -1;
	}

	public void markAllExitsUsed() {
		for (int i = 0; i < room.exit.size; i++){
			exitsUsed[i] = true;

		}
	}
	/*
		just returns any exit
	 */
	public int getNextUnusedExitIndex() {
		for (int i = 0; i < room.exit.size; i++){
			if (!exitsUsed[i] ){


				return i;
			}

		}
		return -1;
	}


	public boolean overlaps(int rx, int ry, int rw, int rh) {
		rx -= 1;
		ry -= 1;
		rw += 2;
		rh += 2;
		return offset.x < rx + rw && offset.x + room.blocks[0].length > rx && offset.y < ry + rh && offset.y + room.blocks.length > ry;

	}

//	public boolean overlaps(RoomEntry entry) {//used for inheriting preserveWalls
//		int rw = entry.room.blocks[0].length + room.blocks[0].length;
//		int rh = entry.room.blocks.length + room.blocks.length;
//		int rx = entry.offset.x - room.blocks[0].length/2;
//		int ry = entry.offset.y - room.blocks.length/2;
//		//rx -= 5;
//		//ry -= 5;
//		//rw += 10;
//		//rh += 10;
//		rw+=2;
//		rh+=2;
//		return offset.x < rx + rw && offset.x  >= rx && offset.y < ry + rh && offset.y >= ry;
//
//	}

public boolean overlaps(RoomEntry entry) {//used for inheriting preserveWalls
	int extra = 1;

	// Plain ints: this runs on the world-job thread, so no shared scratch points.
	int aBLx = offset.x - extra, aBLy = offset.y - extra;
	int aTRx = offset.x + room.blocks[0].length + extra, aTRy = offset.y + room.blocks.length + extra;
	int bBLx = entry.offset.x, bBLy = entry.offset.y;
	int bTRx = entry.offset.x + entry.room.blocks[0].length, bTRy = entry.offset.y + entry.room.blocks.length;

	if (aTRx < bBLx
			||
			aBLx > bTRx
			||
			aTRy < bBLy
			||
			aBLy > bTRy

			) return false;


	return true;

}

	public boolean overlaps(int x, int y, int h) {
		int extra = 1;

		int aBLx = offset.x - extra, aBLy = offset.y;
		int aTRx = offset.x + room.blocks[0].length + extra, aTRy = offset.y + room.blocks.length;
		int bBLx = x, bBLy = y;
		int bTRx = x, bTRy = y + h;


		if (aTRx < bBLx
				||
				aBLx > bTRx
				||
				aTRy < bBLy
				||
				aBLy > bTRy

				) return false;


		return true;
	}
}
