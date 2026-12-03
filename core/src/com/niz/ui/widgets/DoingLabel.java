package com.niz.ui.widgets;

import com.niz.game.GameEngine;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.InputEvent;
import com.badlogic.gdx.scenes.scene2d.Touchable;
import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Stack;
import com.badlogic.gdx.scenes.scene2d.utils.ClickListener;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Scaling;
import com.niz.util.Data;
import com.niz.render.anim.Animations;
import com.niz.game.item.Doing;
import com.niz.game.item.ItemDef;

public class DoingLabel extends Stack{
	
	private static final String TAG = "doing label";
	public int index;
	Image limbImage, typeImage;
	private TextureRegionDrawable limbDrawable;
	public boolean disableDraw;
	private float w;
	private float h;
	public Doing doing;
	public boolean selected;
	private int screenWidth;
	private Actor leftPad;
	private TextureRegionDrawable typeDrawable;
	private long playerId;
	private int slot, hash, doingIndex;

	public DoingLabel(int i, Skin skin, GameEngine engine) {
		index = i;
		//typeImage = new Image(Animations.doingTypeImages[0]);
		limbImage = new Image(Animations.doingLimbImages[0]);
		limbImage.setScaling(Scaling.stretch);
		limbImage.setFillParent(true);
		typeImage = new Image(Animations.doingTypeImages[0]);
		typeImage.setScaling(Scaling.stretch);
		typeImage.setFillParent(true);
		typeImage.setColor(Data.colors[Data.YELLOW_INDEX]);
		setSize(0f, 0f);
		limbDrawable = (TextureRegionDrawable) limbImage.getDrawable();
		typeDrawable = (TextureRegionDrawable) typeImage.getDrawable();
		//addActor(typeImage);
		leftPad = new Actor();
		//leftPad.setWidth(100);
		limbImage.setScale(0f);
		//add(leftPad);
		add(limbImage);//.center().fill();
		add(typeImage);
		//this.setFillParent(fillParent);
		this.addListener(new ClickListener(){
			@Override
			public void clicked(InputEvent event, float x, float y) {
				if (disableDraw) return;
				engine.commands.selectDoing(playerId, slot, hash, doingIndex);
				event.handle();
				super.clicked(event, x, y);
			}
		});
	}

	public void setSelected(Skin skinn) {
		//Gdx.app.log(TAG, "set"+left);
		//limbImage.setSize(w*100f, h*1f);
		
		//cell.padLeft(w*1.7f*.5f);
		leftPad.setWidth(w*.5f*.5f);
		invalidate();
		selected = true;
		limbImage.setScale(.8f);
		typeImage.setScale(.8f);
	}

	public void setNotSelected(Skin skinn) {
		
		//cell.padLeft(w*1.5f*.5f);
		leftPad.setWidth(w*.5f*.5f);
		//cell.padLeft(100);
		invalidate();
		selected = false;
		limbImage.setScale(.7f);
		typeImage.setScale(.7f);
	}
	

	public boolean set(ItemDef def, int i, long playerId, int slot, int hash) {
		this.playerId = playerId;
		this.slot = slot;
		this.hash = hash;
		doingIndex = i;
		setScale(1);
		if (i < def.doings.size){
			doing = def.doings.get(i);
			limbDrawable.setRegion(Animations.doingLimbImages[doing.limbIndex]);
			boolean hasTypeIcon = Animations.doingTypeImages[doing.doingTypeIndex] != null;
			typeImage.setVisible(hasTypeIcon);
			if (hasTypeIcon) typeDrawable.setRegion(Animations.doingTypeImages[doing.doingTypeIndex]);
			disableDraw = false;
			this.setTouchable(Touchable.enabled);
			//setSize(w, h);
		} else {
			disableDraw = true;
			limbImage.setScale(0, 0);
			typeImage.setScale(0, 0);
			this.setTouchable(Touchable.disabled);
		}
		
		return disableDraw;
	}

	public void resize(int screenWidth, float height, int screenHeight) {
		//setX(screenWidth/2);
		w = height;
		h = height;
		this.screenWidth = screenWidth;
		
		//setWidth(screenWidth);
		setSize(w, h);
		limbImage.setSize(w,  h);
		typeImage.setSize(w,  h);
		//setAlignment(Align.center);
		//setY(screenHeight/3*2-(index+1)*height);
		//if (disableDraw)setSize(0, 0);
		invalidate();
	}

}

/**
 * package com.niz.ui.edgeUI;

import com.badlogic.gdx.scenes.scene2d.ui.Image;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.niz.render.anim.Animations;
import com.niz.game.item.ItemDef;

public class DoingLabel extends Table{

	private int index;
	Image limbImage;
	private TextureRegionDrawable drawable;
	private boolean disableDraw;
	public DoingLabel(int i, Skin skin) {
		//super("--"+i, skin, "iteminfo");
		super();
		index = i;
		//typeImage = new Image(Animations.doingTypeImages[0]);
		drawable = new TextureRegionDrawable();
		limbImage = new Image(drawable);
		//addActor(typeImage);
		addActor(limbImage);
		drawable.setRegion(Animations.doingLimbImages[0]);
	
	}

	public void setSelected(Skin skinn) {
		
	}

	public void setNotSelected(Skin skinn) {
		
	}

	public void set(ItemDef def, int i) {
		if (i < def.doings.size){
			drawable.setRegion( Animations.doingLimbImages[i]);
			disableDraw = false;
		} else {
			disableDraw = true;
		}
	}

	public void resize(int screenWidth, float height, int screenHeight) {
		//setX(screenWidth/2);
		float w = height, h = height;
		setX(screenWidth/2 - w);
		//setX(0f);
		//setWidth(screenWidth);
		setSize(w, h);
		//setAlignment(Align.center);
		setY(screenHeight/3*2-(index+1)*height);
//		if (disableDraw) setSize(0f, 0f);
		setY(100);
	}

}
**/
