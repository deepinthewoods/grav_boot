package com.niz.game.commands;

/** UI-facing commands. Feature migrations add methods with ID or value arguments. */
public interface GameCommands {
    void useDoor(long playerId, long doorId);
}
