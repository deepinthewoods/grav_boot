package com.niz.game.system;

import com.niz.game.GameEngine;
import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.component.Health;
import com.niz.game.events.HealthChanged;
import com.niz.game.component.Player;

public class HealthSystem extends EntitySystem {
    ComponentMapper<Health> healthM = ComponentMapper.getFor(Health.class);
    private ImmutableArray<Entity> entities;
    private GameEngine engine;
    private Family playerEntityFamily;

    @Override
    public void addedToEngine(Engine engine) {
        super.addedToEngine(engine);
        playerEntityFamily = Family.all(Player.class).get();
        entities = engine.getEntitiesFor(Family.all(Health.class).get());
        this.engine = (GameEngine) engine;
    }

    @Override
    public void update(float deltaTime) {
        super.update(deltaTime);

        for (Entity e : entities){

            Health health = healthM.get(e);
            if (health.health != health.lastHealth){
                int amount = health.health - health.lastHealth;
                health.lastHealth = health.health;
                engine.events.healthChanged.dispatch(new HealthChanged(e.getId(), amount, health.health,
                        health.maxHealth, health.health < 0, playerEntityFamily.matches(e)));
            }
        }
    }
}
