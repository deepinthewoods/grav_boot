package com.niz.ui;

import com.badlogic.gdx.scenes.scene2d.Stage;
import com.niz.ui.screens.CharacterScreen;
import com.niz.ui.screens.InventoryScreen;
import com.niz.ui.screens.MainMenu;
import com.niz.ui.screens.SettingsScreen;

public final class ScreenController {
    private final Stage stage;
    private final MainMenu menu;
    private final CharacterScreen character;
    private final SettingsScreen settings;
    private final InventoryScreen inventory;

    public ScreenController(Stage stage, MainMenu menu, CharacterScreen character,
                            SettingsScreen settings, InventoryScreen inventory) {
        this.stage = stage;
        this.menu = menu;
        this.character = character;
        this.settings = settings;
        this.inventory = inventory;
    }

    public boolean back() {
        if (stage.getActors().contains(menu.getTable(), false)) return false;
        if (character.on) {
            character.close();
            inventory.changeToHUD();
        } else if (settings.on) {
            settings.back();
            inventory.closeSettings();
        } else if (inventory.on) {
            inventory.toggleInventory();
        }
        return true;
    }
}
