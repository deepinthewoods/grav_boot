package com.niz.ui.elements;

import com.badlogic.ashley.core.Entity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.Actor;
import com.badlogic.gdx.scenes.scene2d.ui.MomentaryTextButton;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.ui.Table;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener;
import com.badlogic.gdx.scenes.scene2d.utils.ChangeListener.ChangeEvent;

/**
 * Created by niz on 29/06/2014.
 */
public class ButtonPad extends UIElement {

	public final Entity entity;
	
	public ButtonPad(Entity e){
		entity = e;
	}
	
    public int input_fwd, input_l, input_r, input_back, input_jump;

    @Override
    protected void onInit(Skin skin) {
        Table table = new Table();

        table.add(new Actor());
        final MomentaryTextButton fwd_btn = new MomentaryTextButton("F", skin, input_fwd, input);
        fwd_btn.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent changeEvent, Actor actor) {
                input.button(input_fwd, false);
                fwd_btn.setCheckedWithoutChanging(false);
                changeEvent.cancel();
            }
        });
        table.add(fwd_btn);
        table.add(new Actor());
        table.row();
        final MomentaryTextButton l_btn = new MomentaryTextButton("F", skin, input_l, input);
        l_btn.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent changeEvent, Actor actor) {
                input.button(input_l, false);
                l_btn.setCheckedWithoutChanging(false);
                changeEvent.cancel();
            }
        });

        table.add(l_btn);
        MomentaryTextButton middle_btn = new MomentaryTextButton("F", skin, input_jump, input);
        middle_btn.addListener(new ChangeListener() {
            @Override
            public void changed(ChangeEvent changeEvent, Actor actor) {
                input.button(input_jump, false);
                fwd_btn.setCheckedWithoutChanging(false);
                changeEvent.cancel();
            }
        });
        table.add(middle_btn);
        final MomentaryTextButton r_btn = new MomentaryTextButton("F", skin, input_r, input);
        r_btn.addListener(new ChangeListener() {
            

			@Override
            public void changed(ChangeEvent changeEvent, Actor actor) {
                input.button(input_r, false);
                r_btn.setCheckedWithoutChanging(false);
                changeEvent.cancel();
               // Gdx.app.log("", "mdsull");
            }
        });
        table.add(r_btn);
        table.row();
        table.add(new Actor());
        final MomentaryTextButton back_btn = new MomentaryTextButton("B", skin, input_back, input);
        back_btn.addListener(new ChangeListener() {
            

			@Override
            public void changed(ChangeEvent changeEvent, Actor actor) {
                input.button(input_back, false);
                r_btn.setCheckedWithoutChanging(false);
                Gdx.app.log("", "mdsull");
                changeEvent.cancel();
            }
        });
        table.add(back_btn);
        table.add(new Actor());



        actor = table;
    }
    
}
