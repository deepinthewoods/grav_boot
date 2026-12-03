package com.niz.game.commands;

/** UI-facing commands. Feature migrations add methods with ID or value arguments. */
public interface GameCommands {
    void requestPath(long playerId, int x, int y);
    void selectCharacter(long id);
    void populatePaperdoll(long playerId, int[] races);
    void editRoomCorner(boolean patch, boolean maximum);
    void finishRoomEdit();
    void saveRoom();
    void equip(long playerId, int itemHash, int slot);
    void selectBeltSlot(long playerId, int slot);
    void selectDoing(long playerId, int slot, int itemHash, int doing);
    void useDoor(long playerId, long doorId);
}
