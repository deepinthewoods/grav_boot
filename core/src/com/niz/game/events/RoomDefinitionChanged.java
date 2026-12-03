package com.niz.game.events;

public record RoomDefinitionChanged(long roomId, int minX, int minY, int maxX, int maxY,
                                    int patchMinX, int patchMinY, int patchMaxX, int patchMaxY) {}
