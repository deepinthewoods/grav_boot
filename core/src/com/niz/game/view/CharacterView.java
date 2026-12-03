package com.niz.game.view;

import com.badlogic.ashley.core.EngineNiz;
import com.badlogic.ashley.core.Entity;
import com.badlogic.ashley.core.Family;
import com.badlogic.ashley.utils.ImmutableArray;
import com.niz.game.component.Player;
import com.niz.game.component.Race;

public final class CharacterView {
    private static final Family PLAYERS = Family.one(Player.class).get();
    public static final int PARTS = Race.TOTAL_BODY_PARTS;
    public static final int RACES = Race.TOTAL_RACES;

    private CharacterView() {}

    public static String partName(int i) { return Race.limbNames[i]; }
    public static String raceName(int i) { return Race.raceNames[i]; }

    public static long playerId(EngineNiz engine) {
        ImmutableArray<Entity> players = engine.getEntitiesFor(PLAYERS);
        return players.size() == 0 ? -1 : players.get(0).getId();
    }
}
