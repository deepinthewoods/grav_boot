package com.niz.observer;

/** Legacy channels remaining during the typed command/event migration. */
public final class SubjectKeys {
    private SubjectKeys() {}

    public static final String SCREEN = "screen";
    public static final String PLAYER_CONTROL = "playerControl";
    public static final String ZOOM_INPUT = "zoominput";
    public static final String ZOOM = "zoom";
    public static final String RESIZE = "resize";
    public static final String INVENTORY_TOGGLE = "inventoryToggle";
    public static final String INVENTORY_REFRESH = "inventoryRefresh";
    public static final String EQUIP_ITEM = "equipitem";
    public static final String POPULATE_PAPERDOLL = "populatepaperdoll";
    public static final String TOAST = "toast";
    public static final String HEALTH = "health";
    public static final String PLAYER_SELECT = "playerselect";
    public static final String ROOM_EDITOR = "roomeditor";
    public static final String MAP_COLLISION = "map collision";
    public static final String CHANGE_LARGE_BUCKETS = "changeLargeBuckets";
    public static final String SAVE = "save"; // TODO(B8) Wire the editor save command.

    public static boolean isKnown(String key) {
        if (key == null) return false;
        switch (key) {
            case SCREEN:
            case PLAYER_CONTROL:
            case ZOOM_INPUT:
            case ZOOM:
            case RESIZE:
            case INVENTORY_TOGGLE:
            case INVENTORY_REFRESH:
            case EQUIP_ITEM:
            case POPULATE_PAPERDOLL:
            case TOAST:
            case HEALTH:
            case PLAYER_SELECT:
            case ROOM_EDITOR:
            case MAP_COLLISION:
            case CHANGE_LARGE_BUCKETS:
            case SAVE:
                return true;
            default:
                return false;
        }
    }
}
