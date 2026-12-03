package com.niz.observer;

/** Legacy channels remaining during the typed command/event migration. */
public final class SubjectKeys {
    private SubjectKeys() {}

    public static final String SCREEN = "screen";
    public static final String PLAYER_CONTROL = "playerControl";
    public static final String POPULATE_PAPERDOLL = "populatepaperdoll";
    public static final String HEALTH = "health";
    public static final String PLAYER_SELECT = "playerselect";
    public static final String ROOM_EDITOR = "roomeditor";
    public static final String CHANGE_LARGE_BUCKETS = "changeLargeBuckets";
    public static final String SAVE = "save"; // TODO(B8) Wire the editor save command.

    public static boolean isKnown(String key) {
        if (key == null) return false;
        switch (key) {
            case SCREEN:
            case PLAYER_CONTROL:
            case POPULATE_PAPERDOLL:
            case HEALTH:
            case PLAYER_SELECT:
            case ROOM_EDITOR:
            case CHANGE_LARGE_BUCKETS:
            case SAVE:
                return true;
            default:
                return false;
        }
    }
}
