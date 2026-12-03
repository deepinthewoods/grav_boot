package com.niz;

import java.io.File;
import java.nio.ByteBuffer;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.EngineNiz.PooledEntity;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.scenes.scene2d.ui.BeltButton;
import com.badlogic.gdx.scenes.scene2d.ui.Button.ButtonStyle;
import com.badlogic.gdx.scenes.scene2d.ui.Skin;
import com.badlogic.gdx.scenes.scene2d.utils.TextureRegionDrawable;
import com.badlogic.gdx.utils.Array;
import com.niz.action.Action;
import com.niz.action.ActionList;
import com.niz.actions.APlayer;
import com.niz.anim.Animations;
import com.niz.component.Inventory;
import com.niz.component.Player;
import com.niz.component.Position;
import com.niz.item.Item;
import com.niz.system.EntitySerializationSystem;
import com.niz.ui.elements.BeltTable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class SaveRoundTripTest extends HeadlessTest {
    @TempDir File directory;
    private final EngineNiz engine = new EngineNiz(null);
    private final EntitySerializationSystem saves = new EntitySerializationSystem();
    private PooledEntity player;
    private Item item;

    @BeforeEach
    void createWorld() {
        engine.addSystem(saves);
        saves.worldDef = new WorldDefinition();
        saves.worldDef.folder = Gdx.files.absolute(directory.getAbsolutePath());
        player = engine.createEntity();
        player.add(Player.class).index = 3;
        player.add(Position.class).pos.set(-3.5f, 14.25f);
        item = new Item();
        item.set(16, 7, .625f);
        item.hash = 73;
        player.add(Inventory.class).addItem(item);
        APlayer action = new APlayer();
        action.lanes = Action.LANE_PATH;
        player.add(ActionList.class).addToEnd(action);
        engine.addEntity(player);
    }

    @Test
    void playerEntityRoundTripsThroughPlayerFile() {
        BeltTable belt = new BeltTable(engine);
        belt.buttons = new BeltButton[0];
        saves.saveAllNow(belt);
        PooledEntity loaded = load(belt);

        assertNotSame(player, loaded);
        assertEquals(player.getId(), loaded.getId());
        assertEquals(3, loaded.getComponent(Player.class).index);
        assertEquals(player.getComponent(Position.class).pos, loaded.getComponent(Position.class).pos);
        Inventory inventory = loaded.getComponent(Inventory.class);
        assertEquals(1, inventory.items.size);
        Item restored = inventory.getItem(item.hash);
        assertNotNull(restored);
        assertNotSame(item, restored);
        assertEquals(item.hash, restored.hash);
        assertEquals(item.id, restored.id);
        assertEquals(item.count, restored.count);
        assertEquals(item.durability, restored.durability);
        ActionList actions = loaded.getComponent(ActionList.class);
        assertEquals(1, actions.size());
        APlayer action = actions.getAction(APlayer.class);
        assertNotNull(action);
        assertEquals(Action.LANE_PATH, action.lanes);
        assertSame(actions, action.parent);
    }

    @Test
    void currentBehaviour_beltDoingSlotIsWrittenButIgnoredOnLoad() {
        Skin skin = new Skin();
        skin.add("inventory", new ButtonStyle());
        BeltTable belt = new BeltTable(engine);
        belt.buttons = new BeltButton[]{new BeltButton(skin)};
        belt.buttons[0].hash = item.hash;
        belt.buttons[0].doingSlot = 2;
        saves.saveAllNow(belt);

        // The final belt entry is the item hash followed by its doing slot.
        byte[] bytes = saves.worldDef.folder.child("player.e").readBytes();
        ByteBuffer entry = ByteBuffer.wrap(bytes, bytes.length - 8, 8);
        assertEquals(item.hash, entry.getInt());
        assertEquals(2, entry.getInt());

        belt.buttons[0] = new BeltButton(skin);
        TextureRegionDrawable[] previous = Animations.itemDrawables;
        try {
            // setFrom looks up an icon, but a headless button can display an empty drawable.
            Animations.itemDrawables = new TextureRegionDrawable[Animations.NUMBER_OF_ITEMS];
            PooledEntity loaded = load(belt);
            assertSame(loaded.getComponent(Inventory.class).getItem(item.hash), belt.buttons[0].item);
            assertEquals(item.hash, belt.buttons[0].hash);
            assertEquals(0, belt.buttons[0].doingSlot);
        } finally {
            Animations.itemDrawables = previous;
            skin.dispose();
        }
    }

    private PooledEntity load(BeltTable belt) {
        Array<PooledEntity> players = new Array<>();
        saves.loadGame(belt, players);
        assertEquals(1, players.size);
        return players.first();
    }
}
