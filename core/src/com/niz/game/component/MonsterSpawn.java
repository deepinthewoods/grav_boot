package com.niz.game.component;

import com.badlogic.ashley.core.Component;
import com.badlogic.gdx.utils.Pool;
import com.niz.game.entity.EntityFactory;

public class MonsterSpawn implements Component, Pool.Poolable {
    public EntityFactory.MobSpawnType type;
    public int z;
    public boolean valid = false;

    @Override
    public void reset() {
		type = null;
		valid = false;
		z = 0;
	}
}
