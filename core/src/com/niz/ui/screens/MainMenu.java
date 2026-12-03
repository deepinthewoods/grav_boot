package com.niz.ui.screens;

import com.badlogic.ashley.signals.Signal;
import com.badlogic.ashley.signals.Listener;
import com.badlogic.gdx.scenes.scene2d.Stage;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.niz.game.GameEngine;
import com.niz.game.commands.WorldMenu;
import com.niz.game.view.InventoryView;
import com.niz.ui.elements.BackgroundDrag;
import com.niz.ui.elements.ItemDisplay;
import com.niz.ui.elements.UIElement;

/**
 * Created by niz on 27/05/2014.
 */
public class MainMenu extends EdgeUI {

    private final Signal<Long> playerSelection;
    private final Listener<Long> selectionListener;
    private final ItemDisplay itemDisplay;
    private final MainMenuTable menuTable;

    public MainMenu(WorldMenu game, GameEngine engine, Skin skin){
        sides[0] = new UITable();
        sides[0].min = new UIElement[1];
        //sides[0].min[0] = new ControllerPad();
        table.row();

        sides[1] = new UITable();
        sides[1].min = new UIElement[1];
        itemDisplay = new ItemDisplay(null, engine);
        itemDisplay.disableTouch();

        //sides[1].max = new UIElement[1];
        table.row();

        playerSelection = engine.events.selectedCharacterChanged;
        selectionListener = (signal, id) -> itemDisplay.setFor(new InventoryView(engine.getEntity(id)));
        playerSelection.add(selectionListener);

        sides[2] = new UITable();
        sides[2].min = new UIElement[1];
        //sides[2].min[0] = new ControllerPad();
        table.row();

        sides[3] = new UITable();
        //sides[3].vertical = true;
        sides[3].min = new UIElement[1];
       // sides[3].min[0] = new BlockSelector();
       // sides[3].max = new UIElement[1];
        //sides[3].max[0] = new BlockColorSelector();
        table.row();

        sides[4] = new UITable();
        sides[4].min = new UIElement[1];
        //expandY[1] = true;
        //sides[4].min[0] = new ControllerPad();
        sides[0].min[0] = itemDisplay;
        table.row();

        sides[5] = new UITable();
        sides[5].min = new UIElement[1];
        //sides[5].min[0] = new ControllerPad();
        table.row();

        sides[6] = new UITable();
        sides[6].min = new UIElement[1];
        //sides[6].min[0] = new ChangeWorldTable();
        //sides[6].table.getCells().get(0).expand();
        table.row();

        sides[7] = new UITable();
        sides[7].min = new UIElement[1];
        //sides[4].min[0]

        menuTable = new MainMenuTable(this, game, skin);
        //menuTable.onInit(skin);
        sides[5].min[0] = menuTable;
        expandX[5] = true;
        expandY[5] = true;
       // sides[7].min[0] = new ControllerButton("T", 0);
        table.row();

        sides[8] = new UITable();
        sides[8].min = new UIElement[1];
        //ButtonPad btnPad = new ButtonPad();
        //sides[8].min[0] = btnPad;
        
        table.row();

        /*for (int y = 0, i = 0; y < 3; y++){
            for (int x = 0; x < 3; x++, i++){
                sides[i] = new UITable();
                sides[i].min = new UIElement[1];
                sides[i].min[0] = new ControllerSlider();
            }
            table.row();
        }*/
        back = new BackgroundDrag();

    }


    public void dispose() {
        playerSelection.remove(selectionListener);
    }

    @Override
    public void addTo(Stage stage) {
        super.addTo(stage);
        //stage.addActor(menuTable.getTable());
        //menuTable.getTable().setSize(500, 500);
    }
}
