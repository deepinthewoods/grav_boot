package com.niz.game.component;

import com.badlogic.gdx.utils.Pool.Poolable;

import com.badlogic.ashley.core.Component;

public class HealthChangeInfo implements Component, Poolable{
    public int amount, health, maxHealth;
    public boolean dead, isPlayer;

	@Override
	public void reset() {
		amount = health = maxHealth = 0;
		dead = isPlayer = false;
	}
}
