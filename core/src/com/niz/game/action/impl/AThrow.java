package com.niz.game.action.impl;

import com.niz.game.GameEngine;
import com.badlogic.ashley.core.ComponentMapper;
import com.badlogic.ashley.core.Family;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.math.Vector2;
import com.badlogic.gdx.utils.GdxRuntimeException;
import com.niz.util.Data;
import com.niz.game.Input;
import com.niz.game.action.core.LimbAction;
import com.niz.render.anim.AnimationContainer;
import com.niz.render.anim.AnimationLayer;
import com.niz.render.anim.LayerGuide;
import com.niz.game.component.Body;
import com.niz.game.component.Control;
import com.niz.game.component.Inventory;
import com.niz.game.component.MovementData;
import com.niz.game.component.OnMap;
import com.niz.game.component.Physics;
import com.niz.game.component.Player;
import com.niz.game.component.Position;
import com.niz.game.component.Race;
import com.niz.game.component.SpriteAnimation;
import com.niz.game.item.Item;

public abstract class AThrow extends LimbAction {
	private static final String TAG = "throw action";
	private static ComponentMapper<Physics> physM = ComponentMapper.getFor(Physics.class);
	private static ComponentMapper<Control> controlM = ComponentMapper.getFor(Control.class);
	private static ComponentMapper<MovementData> moveM = ComponentMapper.getFor(MovementData.class);
	private static ComponentMapper<Body> bodyM = ComponentMapper.getFor(Body.class);
	private static ComponentMapper<Position> posM = ComponentMapper.getFor(Position.class);
	private static ComponentMapper<OnMap> onMapM = ComponentMapper.getFor(OnMap.class);
	private static  ComponentMapper<SpriteAnimation> animM = ComponentMapper.getFor(SpriteAnimation.class);
	private static ComponentMapper<Inventory> invM = ComponentMapper.getFor(Inventory.class);
	private static ComponentMapper<Race> raceM = ComponentMapper.getFor(Race.class);
	Family playerFamily = Family.all(Player.class).get();

	private static Vector2 tmp = new Vector2();
	int angleIndex;
	private int limb_index;
	;
	public boolean started;
	;
	private int guide_layer;
	public int item_layer_index;
	private boolean cooldown;
	//private transient Item item;
	private float throwAngle;
	private int itemKey;

	@Override
	public void update(float dt) {
		//Gdx.app.log(TAG, "update");

		SpriteAnimation anim = animM .get(parent.e);
		Position pos = posM.get(parent.e);
		limb_index = getLimbIndex(anim);
		Control control = controlM.get(parent.e);
		tmp.set(control.rotation);
		Control cont = controlM.get(parent.e);
		if (cont.pressed[Input.SCREEN_TOUCH]){
			if (!started){
				anim.time[limb_index] = 0f;
			} 
		} else {
			started = true;
		}
		if (started){
			if (playerFamily.matches(parent.e))((GameEngine)parent.engine).loop.unPause = true;
			AnimationContainer layer = anim.overriddenAnimationLayers[limb_index];
			if (layer == null || layer.layers.get(0).isAnimationFinished(anim.time[limb_index])){
				if (cooldown)
					isFinished = true;
				else {
					cooldown = true;
					Item item = invM.get(parent.e).getItem(itemKey);
					if (item == null) throw new GdxRuntimeException("item no longer held");
					//item.count--;
					invM.get(parent.e).dirty = true;
					AnimationLayer itemLayer = anim.getLayer(item_layer_index);
					LayerGuide guide = anim.getGuide(guide_layer);
					Item newItem = item.separateOne(parent.engine);
					item.getDef().doThrow(guide, parent.e, parent.engine, throwAngle, newItem, anim.frameIndices[item_layer_index], pos.pos);
					anim.disableAnimationOverride(item_layer_index);
					int animID = Data.hash("throwcooldown"+angleIndex);
					anim.overrideAnimationForLayer(limb_index, animID).layers.get(0);
					if (guide_layer != -1){
						anim.overrideGuide(guide_layer, animID);
					}
					//anim.updateGuides(1, anim.left);
				}
				
			}
			
		} else {//!started
			updateAim(control, anim);
		}
	}

	private void updateAim(Control control, SpriteAnimation anim) {
		float angle = control.rotation.angle();
		throwAngle = angle;
		angle += 10;
		if (angle > 360) angle -= 360;
		int newIndex = (int)angle/20;

		if (newIndex != angleIndex){
			//Gdx.app.log(TAG, "klj  "+newIndex);
			angleIndex = newIndex;
			int animID = Data.hash("throw"+angleIndex);
			AnimationLayer layer = anim.overrideAnimationForLayer(limb_index, animID).layers.get(0);
			anim.time[item_layer_index] = 0f;
			anim.frameIndices[item_layer_index] = 0;
            anim.time[limb_index] = 0f;
            anim.frameIndices[limb_index] = 0;

            Gdx.app.log(TAG, "update aim " + Data.getString(anim.guideIDs.get(guide_layer)) + " " +
				Data.getString(animID)
			);
			if (guide_layer != -1){
				anim.overrideGuide(guide_layer, animID);
			}
			angle -= 10;
			if (angle < 0) angle += 360;
			anim.angles[limb_index] = angle;
			//anim.angles[item_layer_index] = angle;
			if (item_layer_index != -1)anim.angles[item_layer_index] = angle;
			anim.updateGuides(1, anim.left);
		}
	}


	@Override
	public void updateRender(float dt) {
		//Gdx.app.log(TAG, "updaterender");
		/*SpriteAnimation anim = animM .get(parent.e);
		Control control = controlM.get(parent.e);
		if (!started)
			updateAim(control, anim);*/
		update(0f);
	}

	@Override
	public void onEnd() {
		SpriteAnimation anim = animM .get(parent.e);
		anim.disableAnimationOverride(limb_index);
		if (guide_layer != -1){
			anim.disableGuideOverride(guide_layer);
		}
		Race race = raceM.get(parent.e);
		race.limbTotals[limb]--;
		anim.resetItemLimbAngleFlipped(limb);
		anim.resetLayerAngleFlipped(limb_index);
		//anim.syncAllTimesWithLayer(anim.back_leg);
		//Gdx.app.log(TAG, "end "+hashCode());
		anim.time[limb_index] = anim.time[anim.back_leg];
	}

	@Override
	public void onStart() {
		cooldown = false;
		SpriteAnimation anim = animM .get(parent.e);
		limb_index = getLimbIndex(anim);
		guide_layer = getGuideLayer(anim);
		angleIndex = -1;
		isBlocking = true;
		started = false;
		item_layer_index = anim.itemLayersByLimbIndex[limb];
		//AnimationContainer layer = anim.overrideSpriteForLayer(item_layer_index, Animations.itemLayers[1]);
		anim.switchItemLimbToAngleFlipped(limb);
		anim.switchLayerToAngleFlipped(limb_index);
		itemKey = invM.get(parent.e).getActiveItem(limb).hash;
		
	}



}