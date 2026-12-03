package com.niz.game.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.utils.Pool.Poolable;
import com.niz.game.system.BucketSystem;

public class Buckets implements Component, Poolable{
	public int bucket,largeBucket;
	public int x, y;
	public int largeX, largeY;
	public transient BucketSystem bucketSys;
	public long eID;
	@Override
	public void reset() {
		if (bucketSys != null) bucketSys.remove(bucket, largeBucket, eID);
		bucketSys = null;
		eID = 0;
		bucket = largeBucket = x = y = largeX = largeY = 0;
	}
	
	
}
