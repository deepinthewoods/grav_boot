package com.niz.game.events;

import com.badlogic.ashley.signals.Signal;

/** Engine-owned home for one final Ashley Signal per migrated event. */
public final class GameEvents {
    public final Signal<Long> selectedCharacterChanged = new Signal<>();
    public final Signal<HealthChanged> healthChanged = new Signal<>();
    public final Signal<LargeBucketChanged> largeBucketChanged = new Signal<>();
    public final Signal<RoomDefinitionChanged> roomDefinitionChanged = new Signal<>();
    public final Signal<Boolean> roomEditActive = new Signal<>();
    public final Signal<InventoryChanged> inventoryChanged = new Signal<>();
    public final Signal<AimArrow> aimArrow = new Signal<>();
    public final Signal<BeltToast> beltToast = new Signal<>();
    public final Signal<DoorsAvailable> doorsAvailable = new Signal<>();
    /** Dispatched when the simulation stops (true) or resumes (false) for lack of chunks around the players. */
    public final Signal<Boolean> worldStalled = new Signal<>();
}
