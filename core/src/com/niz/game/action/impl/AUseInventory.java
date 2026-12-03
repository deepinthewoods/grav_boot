package com.niz.game.action.impl;

import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.gdx.Gdx;
import com.niz.game.Input;
import com.niz.game.action.core.Action;
import com.niz.game.action.core.LimbAction;
import com.niz.game.component.Body;
import com.niz.game.component.Control;
import com.niz.game.component.Inventory;
import com.niz.game.component.MovementData;
import com.niz.game.component.OnMap;
import com.niz.game.component.Physics;
import com.niz.game.component.Position;
import com.niz.game.component.Race;
import com.niz.game.component.SpriteAnimation;
import com.niz.game.item.Doing;

public class AUseInventory extends Action {	
	private static final String TAG = "use inv action";
	private static ComponentMapper<Physics> physM = ComponentMapper.getFor(Physics.class);
	private static ComponentMapper<Control> controlM = ComponentMapper.getFor(Control.class);
	private static ComponentMapper<MovementData> moveM = ComponentMapper.getFor(MovementData.class);
	private static ComponentMapper<Body> bodyM = ComponentMapper.getFor(Body.class);
	private static ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);
	private static ComponentMapper<OnMap> onMapM = ComponentMapper.getFor(OnMap.class);
	private static ComponentMapper<SpriteAnimation> animM = ComponentMapper.getFor(SpriteAnimation.class);
	private static ComponentMapper<Inventory> invM = ComponentMapper.getFor(Inventory.class);
	
	private static ComponentMapper<Race> raceM = ComponentMapper.getFor(Race.class);

	boolean on;
	//private Item item;
	
	@Override
	public void update(float dt) {
		Inventory inv = invM.get(parent.e);
		Control control = controlM.get(parent.e);
		if (control.pressed[Input.SCREEN_TOUCH]){
			//Gdx.app.log(TAG, "p " );

			if (!on){
				//item = inv.getActiveItem();
				Race race = raceM.get(parent.e);
				Doing doing = inv.getActiveDoing(inv.activeLimb);
                int limb = doing.limbIndex;
                if (race.limbTotals[limb] < 1) {
                    LimbAction a = Action.create(Race.limbThrowActions[doing.doingTypeIndex][limb]);
                    a.reserve(race, limb);
                    a.lanes = a.getLanes();
                    addBeforeMe(a);
                    on = true;
                }
				
			}
			
			
		} else {//not pressed
			//Gdx.app.log(TAG, "notp " );
			if (on){
				on = false;
				//Gdx.app.log(TAG, "release " );
			}
		}
		//inv = invM.get(parent.e);
		
	}

	@Override
	public void onEnd() {
	}

	@Override
	public void onStart() {
	}

}
