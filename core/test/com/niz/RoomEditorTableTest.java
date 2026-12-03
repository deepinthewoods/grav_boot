package com.niz;

import com.niz.game.GameEngine;

import com.niz.game.events.RoomDefinitionChanged;
import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.TextureRegion;
import com.badlogic.gdx.scenes.scene2d.ui.*;
import com.niz.game.component.RoomDefinition;
import com.niz.game.system.RoomSystem;
import com.niz.ui.screens.RoomEditorTable;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RoomEditorTableTest extends HeadlessTest {
    @Test
    void unchangedFramesKeepMenuAndEditsOrReplacementRebuildIt() {
        GameEngine engine = new GameEngine();
        engine.addSystem(new RoomSystem());
        Skin skin = new Skin();
        BitmapFont font = new BitmapFont(new BitmapFont.BitmapFontData(), new TextureRegion(), false);
        skin.add("default", new Window.WindowStyle(font, Color.WHITE, null));
        skin.add("default", new Label.LabelStyle(font, Color.WHITE));
        skin.add("mainmenu", new TextButton.TextButtonStyle(null, null, null, font));
        int[] rebuilds = {0};
        RoomEditorTable table = new RoomEditorTable(engine, skin) {
            @Override
            public void makeMenu(RoomDefinitionChanged room) {
                super.makeMenu(room);
                rebuilds[0]++;
            }
        };
        try {
            EngineNiz.PooledEntity room = engine.createEntity();
            RoomDefinition definition = room.add(RoomDefinition.class);
            engine.addEntity(room);
            engine.render(0);
            engine.render(0);
            assertEquals(1, rebuilds[0]);
            definition.min9.y++;
            engine.render(0);
            engine.render(0);
            assertEquals(2, rebuilds[0]);
            RoomDefinition replacement = new RoomDefinition();
            replacement.min9.set(definition.min9);
            room.add(replacement);
            engine.render(0);
            assertEquals(3, rebuilds[0]);
        } finally {
            table.dispose();
            skin.dispose();
            font.dispose();
        }
    }
}
