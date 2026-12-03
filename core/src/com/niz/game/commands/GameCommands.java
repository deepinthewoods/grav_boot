package com.niz.game.commands;

/** UI-facing commands. Feature migrations add methods with ID or value arguments. */
public interface GameCommands {
    void equip(long playerId, int itemHash, int slot);
    void selectBeltSlot(long playerId, int slot);
    void selectDoing(long playerId, int slot, int itemHash, int doing);
    void useDoor(long playerId, long doorId);
}
