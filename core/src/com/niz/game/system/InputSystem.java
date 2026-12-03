package com.niz.game.system;

import com.niz.game.GameEngine;
import java.util.Iterator;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Engine;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.EntitySystem;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.utils.IntIntMap;
import com.niz.game.Input;
import com.niz.game.component.Control;
import com.niz.game.component.Player;

/**
 * Created by niz on 10/07/2014.
 */
public class InputSystem extends EntitySystem {
    private static final String TAG = "Input System";
    private GameEngine engine;
    Entity[] players = new Entity[Input.MAX_PLAYERS];
    /**
     * Creates an entity system that uses the specified filter
     * as a matcher against entities.
     *
     */
    public InputSystem() {
        
    }

   
    ComponentMapper<Player> playerM = ComponentMapper.getFor(Player.class);
    private IntIntMap pressed = new IntIntMap(), currentlyPressed = new IntIntMap();
	private ImmutableArray<Entity> entities;

   

	

	@Override
	public void addedToEngine(Engine engine) {
		this.engine = (GameEngine) engine;
		entities = engine.getEntitiesFor(Family.all(Player.class).get());
    }

	@Override
	public void removedFromEngine(Engine engine) {
		// TODO Auto-generated method stub
		super.removedFromEngine(engine);
	}

	public void applyTouch() {
		if (!engine.screenInput.hasPendingInput()) return;
		Entity first = players[0];
		engine.screenInput.apply(first == null ? null : first.getComponent(Control.class));
	}

	@Override
	public void update(float deltaTime) {
		for (int n = 0; n < Input.MAX_PLAYERS; n++){
			players[n] = null;
		}
		Iterator<Entity> eiter = entities.iterator();
		while (eiter.hasNext()){
			Entity e = eiter.next();
			Player player = playerM.get(e);
			players[player.index] = e;
		}
		
        applyTouch();
        if (entities.size() == 0) return;
        IntIntMap tmp = pressed;
        pressed = currentlyPressed;
        currentlyPressed = tmp;
        currentlyPressed.clear();
        for (int n = 0; n < Input.MAX_PLAYERS; n++) {
            Entity player = players[n];
            Control control = player == null ? null : player.getComponent(Control.class);
            for (IntIntMap.Entry entry : Input.keys[n]) {
                boolean down = Gdx.input.isKeyPressed(entry.key);
                if (down) currentlyPressed.put(entry.key, entry.value);
                if (control != null && (down || pressed.containsKey(entry.key))) {
                    control.pressed[entry.value] = down;
                }
            }
        }
	}

}
