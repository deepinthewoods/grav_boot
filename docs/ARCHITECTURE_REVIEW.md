# Grav Boot — Architectural Review

*2026-12-03. Read-only review; no game code was changed.*

**Sources**
- Claude: four analysis passes, covering observers/UI, entity creation and layout, rendering/shader/performance, and ECS/actions. I checked the key claims against the code myself.
- Codex: an independent full review.
- Antigravity: ran its own five-part audit, but the process was stopped when the machine ran low on memory, before it wrote anything out. None of its findings are included.

Codex and the Claude rendering pass worked independently and reached the same diagnosis of the zoom/lighting bug.

**How to read this**
- File references are `path:line` under `core/src/com/niz/` unless a fuller path is given.
- ✅ means verified by reading the code. 🔶 means likely, but needs a runtime check (use the `run-game` debug bridge).
- Effort is S, M or L.

---

## 0. TL;DR

1. **Real bugs come first, and they're cheap.** Each one below is a small fix (§1).
   - Save worlds are deleted on every launch.
   - Preferences are never loaded.
   - Item pickup corrupts entity and component pools.
   - Lights drift away from their sources when zoomed out.
   - The shader reads the wrong slots of the light table.
   - Several GPU resources leak.
2. **Zoom bug cause found** (✅). World and sprites are drawn into an off-screen buffer at zoom 1, and that buffer is scaled by 1/zoom when drawn to the screen. Lights are projected through the *zoomed* camera. A light at distance *d* from screen centre therefore lands at *d/z²* instead of *d/z*. The fix is to project lights through `mapDrawCamera`. It does not touch any pixel-snapping cast.
3. **Lighting shader.** Fix the data-path bugs first, then optimise.
   - The loop already has a constant bound of 4, so unrolling it by hand buys little.
   - The real costs are 12 texture fetches per fragment, of which about 6 are redundant, plus repeated normalise/sqrt work inside the loop.
   - Hoisting loop-invariant work roughly halves the fetches and keeps the output pixel-identical.
4. **Observer system.**
   - 26 string keys, of which about 9 are dead or have one side missing.
   - One catch-all `"screen"` channel carries touch input, door UI and editor OK buttons.
   - A collision "veto" is implemented as an event.
   - One equip path sends on the wrong subject, so `RaceSystem` never hears it.
   - **Proposal:** split into **Commands** (UI → game, typed, applied on the simulation tick), **Events** (game → UI, typed, fired after the state change is committed), **Queries** (UI reads state through read-only views) and **Hooks** (synchronous decisions as plain interfaces). Use Ashley's own typed `Signal<T>` rather than strings. Migrate one feature at a time (§2).
5. **Entity creation** is spread across 2 factories, about 25 actions, about 12 systems, 2 item definitions and `GameInstance`. It also mixes three allocation strategies. **Proposal:** one `com.niz.entity.EntityFactory` built from small typed recipes, with separate *spawn* and *restore* paths and one pooling rule (§3).
6. **`GameInstance`** (731 lines) is doing about 9 different jobs. Split it into bootstrap, assets, input routing, UI shell, world session, game loop and debug HUD (§3.3).
7. **Pixel snapping.** About 60 sites are catalogued in Appendix A. Leave them alone. Tag each with a `// PIXEL-SNAP` comment and protect them with golden-image screenshot tests before any render refactor (§4.5).
8. **There are no tests.** Before any of the larger refactors, add two kinds of safety net (§7):
   - headless simulation tests;
   - golden-image tests driven through the existing debug bridge.
9. **Animation frame indices and layer constants: deferred, as you asked.** §6 covers the future design and the snapshot harness it would need.

---

## 1. Bugs found

| # | Bug | Evidence | Status | Fix (effort) |
|---|---|---|---|---|
| B1 | **Worlds wiped on every launch.** `Main.create()` deletes `DungeonPunch/_worlds`, which is also where the menu looks for saved worlds. On Android that means saves never survive a restart. Nothing saves on `pause()` or `dispose()` either. | `Main.java:28`, `GameInstance.java:662-669` | ✅ | Remove the delete (or put it behind a dev flag). Save on `pause()`. **S** |
| B2 | **Prefs never load.** The read path is `"DungeonPunch" + "prefs"`, which gives `DungeonPunchprefs`. The write path is `"DungeonPunch/prefs"`. | `Main.java:31` vs `Main.java:124` | ✅ | Use `child("prefs")` in both places. **S** |
| B3 | **Item pickup corrupts the pools.** See the walkthrough below this table. | `system/PickUpCollisionsSystem.java:78-82`, `EngineNiz.java:184,500,559` | ✅ in code, 🔶 runtime | Pass `Item` out by copy, or remove it properly. Free the entity only after the deferred remove has run. Check `engine.getEntities().size()` across pickups. **S** |
| B4 | **Lights drift when zoomed.** Explained in §4.1. | `LightUpdateSystem.java:141`, `CameraSystem.java:158-161`, `BufferEndSystem.java:108-113` | ✅ | Project lights through `mapDrawCamera`. **S** (then check visually) |
| B5 | **Shader reads the wrong light-table slots.** Explained in §4.2. | `lightingtoon.frag:60,69`, `MapRenderSystem.java:425-456` | ✅ | Index by `layer*4+i`. **S**, but visible. Lights may look different (arguably as you originally intended). |
| B6 | **Uniform locations borrowed from the wrong program.** `u_index_texture`, `Resolution` and `Zoom` are looked up on `shaderSys.shader` but set on `charShader`. It only works because both programs happen to be linked from identical source. | `SpriteAnimationSystem.java:175,269,282`, `LightUpdateSystem.java:94-95` | ✅ | Use one program (they're identical) or look up locations per program. **S** |
| B7 | **The equip event goes to the wrong subject.** `InventorySystem.equipStartItems` sends `EQUIP_ITEM` on `inventoryRefresh`, but `RaceSystem` listens on `equipitem`. Starting gear may not update the character's appearance layers. | `InventorySystem.java:102`, `RaceSystem.java:63` | ✅ | Covered by the §2 migration. **S** |
| B8 | **The room editor's Save button does nothing.** It publishes `SAVE_ROOM` on `"save"`, which has no subscriber. | `ui/edgeUI/RoomEditorTable.java:61` | ✅ | **S** |
| B9 | **The existing-player load branch is empty.** `startWorld` falls through to `startNewGame`. Belt "doing" slots are written on save but never applied on load. | `GameInstance.java:718`, `EntitySerializationSystem.java:76,111` | ✅ (Codex) | **M** |
| B10 | **GPU leaks.** See the list below this table. | `component/Map.java:71-72`, `anim/SpriteCacheNiz.java:77,81,120,423` | ✅ | One owner per render resource. **M** |
| B11 | **Every frame, if the action list is ever empty, this throws.** `ActionList.containsAction/getAction/remove/clear/size` call `getFirst()` on a possibly-empty list, which throws. `GameInstance.java:530` calls it every frame. | `action/ActionList.java:170-216`, `DoublyLinkedList.java:43` | ✅ | Guard the empty case. **S** |
| B12 | **`getAction` and `remove(Class)` have the type check backwards.** They use `a.getClass().isAssignableFrom(clas)`, while `containsAction` uses the correct direction. `AAutoBuild` and `ABuildBox`/`ABuildUnder` dereference the result without a null check. | `ActionList.java:172,181,190` | ✅ | **S** |
| B13 | **Touch during loading crashes.** The input processor is installed at loader step 4, but it dereferences `CameraSystem` (added at step 12) and `PlayerSystem` (step 25). | `GameInstance.java:207-214,238` | ✅ | Install the processor last, or null-guard it. **S** |
| B14 | **`leftBatch` is never assigned.** It's passed as null to `AutoGibSystem`, which dereferences it for left-facing gibs. | `GameInstance.java:109,321`, `AutoGibSystem.java:243` | ✅ 🔶 (depends on whether `left` is ever true) | **S** |
| B15 | **Listener leak.** `ACameraFollowPlayer.onStart` adds a new anonymous `"zoom"` observer on every start and never removes it. | `actions/ACameraFollowPlayer.java:142-159` | ✅ | **S** |
| B16 | **The engine stays stuck if a system throws.** `update()` and `render()` set the `updating`/`render` flags without `try/finally`. After an exception, every add and remove is deferred forever. | `EngineNiz.java:323-337,782-786` | ✅ | **S** |
| B17 | **Zoom has no limit.** The clamp is commented out and `ZOOM_DETENT_MAX` is never used. | `system/ZoomSystem.java:51-60` | ✅ | **S** |
| B18 | **Monster spawning is disabled.** `SpawnSystem.spawn()` is commented out, so `generateMob` can never run. | `system/SpawnSystem.java:44` | ✅ (intentional?) | Your call. |

**B3 walkthrough.** During `update()`:
1. `removeEntityNoPool(e)` only *schedules* the removal.
2. `e.remove(Item.class)` returns the component without removing it, because pooling is disabled.
3. `freeEntity(e)` then resets the entity straight away. That clears `poolingDisabled` and zeroes the uuid. Calling `removeAll()` also frees the `Item` back to the component pool, even though the `Inventory` still holds it.
4. When the deferred remove finally runs, `getId()==0` makes it return early. A dead, empty entity is left in `engine.entities` while also sitting in the pool.
5. If the item stacked, `addItem` *also* returns it to `Pools`, so it's freed twice into two different pools.

**B10 list.**
- Each `Map` makes its own texture and compiles its own shader, and neither is ever disposed.
- `BufferStartSystem` creates a new full-screen `lightDistanceBuffer` on every width change without disposing the old one. That buffer is unused anyway, as is `mapBuffer`.
- The FBO is only rebuilt when the *width* changes, so a height-only resize (Android system bars, rotation) leaves it the wrong size.
- About 7 `ShaderProgram`s, the fonts, the batches, the logo and several Pixmaps are never disposed.

---

## 2. Observer / subject system and the UI ↔ game boundary

### 2.1 What exists today

- `EngineNiz.getSubject(String)` hashes the key with `String.hashCode()` and **creates the subject if it doesn't exist** (`EngineNiz.java:771-780`). A typo therefore makes a new private channel, and nothing reports the mistake.
- `Subject.notify(Entity, Event, Object)` sends every event to every observer on that subject. Observers filter on an enum and cast an untyped `Object` payload.
- The 37-value `Event` enum and the 26 string keys are **two overlapping naming schemes**.

**Live keys.** These have both a publisher and a subscriber:

| Key | Carries | Problems |
|---|---|---|
| `screen` | Touch/drag/pinch from background widgets, belt OK, room OK enable/disable, door prompt (sent every frame from `APlayer`) | Catch-all. `InputSystem` forwards *every* event on it, door and editor events included, to `playerControl`. |
| `playerControl` | Keyboard buttons plus forwarded `screen` events | `SLIDER_PRESSED` is a no-op. |
| `zoominput` → `zoom` | Wheel/pinch input → smoothed zoom, sent **every frame** to 7 observers | Several observers store the value and never use it. `ParallaxBackgroundSystem` writes it into a **static**. One observer leaks (B15). |
| `resize` | Screen dimensions → 10 observers | Most don't check the event type. One of them (`ShaderSystem`) writes a `Resolution` value that is overwritten every frame anyway. |
| `inventoryToggle` | ESC/back | The payload is a **mutable `BooleanInput` used as an out-parameter**. `CharacterScreen` flips it and `InventoryScreen` reads it, so the result depends on registration order. |
| `inventoryRefresh` | Belt refresh, belt de-dupe, inventory refresh *and* `EQUIP_ITEM` | Four concerns on one channel. `EQUIP_ITEM` is ignored here (B7). |
| `equipitem` | UI equip → `RaceSystem` changes appearance layers | Split with the above. |
| `populatepaperdoll` | Race selection → `RaceSystem` | Near-duplicate of the dead `refreshpaperdoll`. |
| `toast` | Belt and doing-label UI | The payload contains the mutable `BeltButton` itself. |
| `health` | `HealthSystem` → HUD | **This is the clean one.** Use it as the model. |
| `playerselect` | Character selection → main menu | Published *before* `addEntity` (`PlatformerFactory.java:257-259`). |
| `roomeditor` | Editor edits (UI → game) *and* room definition refresh (game → UI, every frame, and it **rebuilds the whole table each time**) | Commands and views share one channel. Per-frame UI rebuild. |
| `map collision` | `MapCollisionSystem` → `BitmaskedCollisionsSystem` sets `disabled`, which the publisher **reads on the next line** | This is a synchronous veto disguised as an event. The key also contains a space. |
| `changeLargeBuckets` | Bucket change → `OnMapSystem` | Payload is sometimes a position and sometimes null. |

**Dead or one-sided keys.**

| Key | Problem |
|---|---|
| `worlddef` | Never published. `GameInstance.worldDef` is therefore always null. |
| `refreshpaperdoll` | No publisher. |
| `savegame` | Looked up, never used. |
| `save` | No subscriber (B8). |
| `dragblock` | Published every frame, no subscriber. |
| `h` | Published, no subscriber. |
| `changeSmallBuckets` | Its publish call is commented out. |
| `backgroundTouched`, `screenClicked`, `screenDragged`, `screenPinched` | Their widget classes are never constructed. |

Separately, `UIElement`'s `AutoObserver` auto-binding is never configured anywhere.

**UI writing game state directly** (UI → game):
- `InventoryScreen.java:149-156` teleports the player by writing `Position` straight from a door-button click. `DoorSystem` has its *own* door logic, which also handles level exits and clears `OnDoor`.
- `BeltTable.java:146-157` and `ItemDisplay.java:133-134` call `inv.setActiveItem` and set `dirtyLimbs`.
- `InventoryScreen` does world rendering inside the UI draw: `spriteRenderer.drawColors()`, `map.drawAllWhiteColorRamp()` and the static `SpriteAnimationSystem.indexBuffer`.
- `MainMenuTable` calls `game.startWorld()` and pokes `game.engine.tick`.

**Game calling UI directly** (game → UI):
- `InventorySystem.equipStartItems(Entity, InventoryScreen)` reads `invScr.belt.buttons`.
- `EntitySerializationSystem.saveAllNow(BeltTable)` reads the belt buttons.
- `PlayerInputSystem` calls `invScreen.setDrawArrow`.
- `Factory` takes `BeltTable` and `InventoryScreen` as parameters. **Belt assignments live only in UI widgets**, which is why save and load have to reach into the UI.

**Statics used as message channels:**
- `GameInstance.unPause`, which actions set and the game loop reads.
- `GameInstance.paused`.
- `CameraSystem.onePixel`, which `DragControllerSystem` reads.
- `ParallaxBackgroundSystem.zoom`.
- `Main.prefs`.
- `Inventory.defaultItem`.
- `Animations.*`.

### 2.2 Proposed philosophy

> **The game owns state. The UI asks for changes (commands) and watches for results (events and queries). Nothing in `ui/` writes a component.**

Four channel types, each with one rule:

| Channel | Direction | When it runs | Typing | Example |
|---|---|---|---|---|
| **Command** | Input/UI → game | Queued, then applied at the **start of the next simulation tick** by the system that owns it | A method on a typed interface. Arguments are IDs and plain values, never widgets or live components. | `commands.useDoor(playerId, doorId)`, `commands.equip(playerId, itemHash, slot)`, `commands.selectCharacter(id)`, `commands.saveRoom()` |
| **Event** | Game → anyone | Fired by the owning system **after** it has committed the change. Synchronous dispatch is fine. | One Ashley `Signal<T>` per event, with an immutable or copied payload. | `events.healthChanged`, `events.inventoryChanged(playerId, revision)`, `events.selectedCharacterChanged`, `events.doorsAvailable` |
| **Query / view** | UI reads game | Any time | A read-only accessor or view model | `InventoryView.get(playerId)`, `PlayerView.health()` |
| **Hook** | System → system, synchronous decision | Inline | A plain Java interface injected at wiring time. **Not** an event. | `CollisionFilter.shouldCollide(a, b, contact)` replaces `"map collision"` |

**Continuous input is not a command.** Held movement buttons, aim angle and pinch work fine as a *mailbox*: `InputSystem` writes the latest held state and aim into the `Control` component once per frame. Keep that, but keep press/release edges in order between ticks.

**Presentation state is not game state.**
- Zoom, resize, which screen is open, toasts and OK-button enabled state belong to a **view layer**:
  - a `ViewState` owned by the render side, holding camera zoom and target size;
  - a `ScreenController` in `ui/` that routes the back button to the active screen.
- None of these need the engine.
- This also removes the shared, mutated `BooleanInput` "who handled ESC" protocol.

**Concrete types.**
- Ashley 1.6 already ships `com.badlogic.ashley.signals.Signal<T>` and `Listener<T>`.
  - They are typed per signal and need no string keys.
  - `dispatch()` iterates a snapshot, so a listener can remove itself during dispatch. Today's `Subject` can't do that safely.
- Core compiles as Java 17, so listeners can be lambdas.
- Have `add` return something removable, or require every screen, system and action to remove its listeners in `removedFromEngine`, `dispose` or `onEnd`.

**Where the code lives.**

```
com.niz.game.commands   GameCommands (interface), CommandQueue, CommandSystem (drains at tick start)
com.niz.game.events     GameEvents (one final field per Signal<T>), payload classes
com.niz.game.view       read-only views / view models the UI may query
com.niz.ui              screens + widgets: depend ONLY on commands, events, view
com.niz.render          ViewState (zoom/resize), render pipeline
```

Dependency rule: `ui → game.{commands,events,view}`, never `ui → component/system`. You can enforce this later with a simple import check in a test.

### 2.3 Migration plan (one feature at a time)

0. **Safety net (S).**
   - Make `getSubject(String)` check a fixed list of known keys and log or throw on unknown ones.
   - Delete the dead subjects listed in §2.1.
   - Rename `"h"`.
   - Stop the per-frame `dragblock` and `ON_DOOR` spam.
   - Make `RoomEditorTable` rebuild only when the room actually changes.
1. **Doors (M).**
   - Add `commands.useDoor(playerId, doorId)`, handled by `DoorSystem`.
   - Route both the button path and the automatic path through it.
   - `DoorSystem` publishes `doorsAvailable` and the UI draws from that.
   - Removes the `Position` write in `InventoryScreen`.
2. **Inventory, belt and equip (M–L).**
   - Move belt assignments into game state, e.g. a `Belt` component. This one change cleans up B7, B9, `equipStartItems(…, InventoryScreen)` and the serializer reaching into `BeltTable`.
   - `commands.equip(...)` and `events.inventoryChanged(playerId, revision)`.
3. **Collision (S).** Replace `"map collision"` with an injected `CollisionFilter` hook. Keep it synchronous; queuing it would change physics results.
4. **Zoom and resize (M).**
   - `ZoomSystem` writes `ViewState`, and render systems read it.
   - Stop broadcasting to 7 observers every frame.
   - `ParallaxBackgroundSystem.zoom` stops being static.
5. **Character select, paperdoll, toast, room editor.** Same pattern.
6. **Retire** `Subject`, `Observer`, `AutoObserver`, the `Event` enum and `EngineNiz.subjects`.

**Watch out for:** subscriber order and timing.
- Some handlers run in the middle of a system's `update()`.
- Entity adds and removes are deferred inside `update()` but immediate when they come from UI clicks.
- Before migrating a feature, record what happens today with a debug-bridge script, then compare after.

---

## 3. Entity creation and code organisation

### 3.1 Where entities are built today

| Builder | What | Notes |
|---|---|---|
| `PlatformerFactory.makePlayer` (`:157-209`) | Base actor used by players, select candidates, pathfinding probes and mobs | Mixes `engine.createComponent`, `Pools.obtain` and `new` **in one method**. Adds `new Inventory()`, which callers then replace. |
| `PlatformerFactory.makeLevelSelection / makePathfinder / createCamera / createMapGenerationAgent` | Select screen, probes, camera, generator | `playerselect` is published before `addEntity`. |
| `RunnerFactory` (331 lines) | Parallel copy of everything above | **Dead.** Only mentioned in a comment at `GameInstance.java:130`. |
| `GameInstance` | Dragger, camera, `Pathfind` on touch, `SelectedPlayer` | |
| `OverworldSystem` | Map chunk entities (built twice, identically, `:488` and `:566`), worker entities | |
| `RoomSystem` | Drag-block handles (built twice, differing only in field names, `:116-133` and `:149-166`) | |
| `APlace` / `ADestroy` | Identical outline + line marker pair (`:268-284` / `:294-309`) | The two classes are about 70% duplicated overall. |
| `AAgentBuildMap` | Doors (two near-identical builders), level entrance/exit, spawn markers, `RoomDefinition` | `AGenerateEntities` duplicates the spawn marker. |
| `ItemDef.doThrow`, `BlockPlaceDef.doPlace` | Projectiles, placement animation | Item *data* classes building entities. Both create a `Body` they never attach. |
| `AutoGibSystem` (in `com.badlogic.gdx.graphics.g2d`!) | Gibs | |
| `ALoadEntities.readEntity` | Restored entities | Bypasses `createComponent`, which is correct for restore but undocumented. |

**Pooling rules are inconsistent.**
- Components come from three sources.
- `PooledEntity.removeInternal` returns components to the *engine* pool, even ones that came from `Pools.obtain`.
- About 10 component types (`Light`, `DragOption`, `DragBlock`, `Pathfind`, `LineBody`, …) aren't `Poolable`, so recycled instances keep stale state.
- `Control.reset()` is empty.
- Actions are obtained from `Pools` about 60 times but are **never freed**, so action pooling doesn't really happen.

### 3.2 Proposal: one factory, small recipes

```
com.niz.entity
  EntityFactory          // the only place that calls engine.createEntity() for gameplay entities
    spawnCharacterBody(...)     -> shared body; variants below add to it
    spawnSelectCandidate(...), spawnPathProbe(...), spawnMob(...)
    spawnProjectile(itemDef, from, dir)
    spawnBlockPreview()  -> returns ids of outline+line (APlace/ADestroy share it)
    spawnDoor(...), spawnLevelEntrance(...), spawnSpawnMarker(...)
    spawnMapChunk(...), spawnGibs(...), spawnDragHandle(...)
  EntityRestorer         // restore path: saved components + saved id -> addEntityNoID
  recipes/*              // small, typed, testable component-set builders
```

**Rules.**
1. **Spawn** fully initialises a detached entity, adds it to the engine **once**, and returns its ID. **Restore** is a separate path that keeps the saved ID.
2. All components come from `engine.createComponent`. Every mutable component implements `Poolable` with a complete `reset()`. Actions are pooled through one helper that both obtains and frees them, or not at all; pick one.
3. *When and where* to spawn stays with the caller (the system or action). *What* gets built belongs to the factory.
4. Platformer vs runner becomes a mode config, not a copied factory. Or delete Runner; your call.
5. **Order of work:**
   - `spawnBlockPreview` first: two callers, identical, low risk.
   - Then map-gen doors, entrances and spawn markers.
   - Then the character body and its variants. **Keep "select candidate → player" as a change to the *existing* entity**, the way `SelectedPlayerSystem` does it today.
   - Snapshot each recipe's component set, field values and action order before and after (§7).

### 3.3 Split `GameInstance` (731 lines)

Today it is all of the following:
- composition root;
- the loader state machine (a 30-case `switch` that adds about 50 systems, in an order that matters but isn't written down anywhere);
- asset loader;
- an inline `InputProcessor` with debug keys C and X, plus a touch handler that reaches into systems;
- UI construction and cross-wiring;
- viewport and resize maths;
- session start;
- the fixed-step loop and pause heuristic;
- a debug HUD that formats strings every frame.

Proposed split:

| New piece | Takes over |
|---|---|
| `Bootstrap` | An explicit list of load phases (keep the progress bar). Systems are wired *after* all of them exist, so `getSystem()` order traps go away. |
| `Assets` | Owns and disposes atlases, fonts, skin, textures, shaders and batches. |
| `InputRouter` | Turns key, touch and scroll input into commands or `ViewState` changes. Debug keys live behind a dev flag. |
| `UiShell` / `ScreenController` | Stage, viewport, screens, back-button routing. |
| `WorldSession` | The current `WorldDefinition`, start/load/save. Replaces the 5 duplicated `def` writes and the dead `"worlddef"` subject. |
| `GameLoop` | Fixed step plus pause state. Replaces the statics `accum`, `paused` and `unPause`. |
| `DebugHud` | Builds its strings only when enabled, and at most every N frames. |

### 3.4 Package layout

- **Game code inside `com.badlogic.*`:**
  - `AutoGibSystem`, `MapGibSystem` and `BlockPart` in `gdx.graphics.g2d`;
  - 17 game widgets in `gdx.scenes.scene2d.ui`;
  - the A* copy (with game constants, importing `com.niz.astar`).
  - Keep a class in a forked package only where it needs package-private access. Move the rest under `com.niz`.
- **`EngineNiz` imports game classes** (`Factory`, `Data`, `Subject`, `PathfinderPreLog`). The engine shouldn't know about the game.
- **The `RenderSystem` name is misleading.** It actually means "runs once per frame instead of on the fixed tick". `OverworldSystem`, `RoomSystem`, `WorkerSystem`, `ZoomSystem` and `PlayerInputSystem` are "render" systems doing game logic at frame rate. Rename it to `FrameSystem`, or split into `SimulationSystem` / `PresentationSystem`.
- **Packages:**
  - `action` vs `actions`: framework vs concrete. Rename them `action.core` and `action.impl`, or similar.
  - `ui`, `ui/edgeUI` and `ui/elements` overlap.
  - `PreRenderSystem` and `ASelectedLight` sit in the root package.
  - `WorkerThread` is in `system`.
  - `component/Inventory` holds item-definition loading.
  - `component/Map` holds a GPU cache.
- **Suggested top level:** `app` (Main, bootstrap), `game` (components, systems, actions, entity, commands, events), `world` (map, chunks, mapgen, persistence), `render`, `ui`, `util`. Do it with IDE moves, one package per commit. **Check first:** `ActionList.write` serialises concrete action class names, so moving action classes can break old saves.

### 3.5 Dead code to remove

All of these have zero references. Remove them in small groups, building after each group.

- **Actions:** `AThrowTailold`, `ATail`, `ABuildFloor`, `ABuildWall`, `AAgentBuildMap2` (1028 lines), `ABuildMap`, `AMapPlanner`, `aFollowRunConnection`.
- **Rendering and caching:** `SpriteCacheFBO`, `SpriteCacheVBO`, `Anima`, `MapGibSystem`.
- **Utilities:** `CopyOfSimplexNoise`, `FastNoise`, `ColorData`, `NoneViewport`, `ActionContainer`, `Constraint`, `Tags`/`roll.Tag`.
- **Systems:** `BucketCollisionsSystem`, `SimpleCameraSystem`.
- **Components:** `ClientComponent`, `InputDigest`, `PhysicsParticle`, `SpriteIsRenderBehind`, `Vector3Input`.
- **UI:** `ClickDragListener`, `ColorPicker`, `VectorInputButton`, `TestUI`, `TextDoingLabel`, `ActorGestureListenerNiz`, `BackgroundAngularTouch`, `BackgroundClick`, `NullClickDrag`.
- **The `RunnerFactory` cluster** (`AAgentBuildMapRunner`, `AAgentRandomBuildPlatforms`, `ALoopAroundMap`), if you don't want runner mode.
- **Assets:**
  - every `* - Copy.frag` and `* (copy 1).frag`, and `android/assets/New Folder/`;
  - `*.atlas.old` and `tiles.png.old`;
  - `rooms/disabled - Copy`;
  - the empty root `roomsList.txt`.
- **Shaders compiled at startup but never bound:** `lightingtoonleft`, `lightingtooncoeffs`, `lightingtoonpos`, `lightingtoonramp`. The coefficients and positions shaders also declare 6 layers, while the Java side uses 7.
- **Also:** the `CopyOf*` files, and `if (true || …)` blocks such as `ParallaxBackgroundSystem.java:162`.

---

## 4. Rendering, lighting shader and zoom

### 4.1 The zoom bug, explained (B4)

1. `CameraSystem` sets `camera.zoom = zoom`, but pins `mapDrawCamera.zoom = 1f` (`:154-161`).
2. Map tiles and sprites draw into a screen-sized FBO through `mapDrawCamera`, at zoom 1.
3. `BufferEndSystem` draws that FBO to the screen at `w/zoom × h/zoom` (`:108-113`).
4. `LightUpdateSystem` projects lights through **`camera`**, the zoomed one (`:141-166`), into normalised coordinates. The shader compares those coordinates with `gl_FragCoord` *in FBO space*.

So a feature at offset *d* from the centre ends up at *d/z* on screen, while its light ends up at *d/z²*. At zoom 1 nothing is wrong, and the error grows with zoom and with distance from the centre.

**Fix:** use `camSys.mapDrawCamera` at `LightUpdateSystem.java:141`. The commented-out `zoomOutCamera` line suggests you were heading this way. Verify with the debug bridge by screenshotting an off-centre torch at zoom 1, 2 and 3.

**A separate design point (not a bug).** Because the world is rendered once at zoom 1 and then shrunk, **zooming out can never show more world**. The image just gets smaller, with parallax visible in the margins (blending is off during the blit). If "zoom out to see more" is what you want, tile culling, sprite projection and the FBO size have to follow the zoomed view. That is a bigger change, and it runs into the pixel-snapping rules, so treat it as a later project.

Also:
- clamp zoom (B17);
- rebuild the FBO when either dimension changes, not just width (B10).

### 4.2 Shader data-path bugs (fix before optimising)

The 128×66 "index texture" holds the palettes, falloffs, light positions and the toon ramp. The CPU writes light data in the order `pixel = layer*4 + light`. The shader reads it like this:
- **Falloff:** `vec2(layerIndex * LAYERS_SPACE, …)` has no `+i`, so **every light uses light 0's falloff** for that layer.
- **Position:** `vec2(float(i) * ONE_PIXEL, …)` has no layer term, so **every layer uses layer 0's light positions**. Per-layer `yOffset` (e.g. map-back at 16·PX vs sprites at 2·PX) never reaches the shader.
- **Sampling at texel edges.** Lookups land at `i/128` rather than texel centres `(i+0.5)/128`. With nearest filtering, rounding can pick the neighbouring texel on some GPUs.
- **8-bit light positions.** Positions are packed through 8-bit vertex colours, so they snap to 1/255 of the screen (about 4 px on a 1080-wide phone). The out-of-range sentinels for empty slots (`111110`) clamp to a faint light in the top-right corner.
- **`AmbientColor[int(layerIndex)]` (line 113) is never set**, so it does nothing. It is also a non-constant index into a uniform array, which GLES2 fragment shaders don't guarantee to support. Delete it.
- **`LightColor[]` is unused.**
- **Two lighting programs are compiled from identical source** (`shader` and `charShader`, B6).

**Recommendation:** send the 4 selected light positions (vec3) and per-layer falloffs as **uniforms** rather than through the texture. That is 4 + 7 vec3s, well within GLES2 limits. It removes the quantisation and all the position and falloff fetches, and drops the coefficients and positions draw passes.

**Getting a baseline.** Fixing these indexing bugs will change how lighting looks. To have a reference to compare against:
1. Fix the indexing.
2. Look at it.
3. Decide whether that is the intended look.
4. Capture golden images.
5. Only then optimise.

### 4.3 Shader cost and optimisations (`lightingtoon.frag`)

**Cost today:**
- 12 fetches per fragment: diffuse, palette, normal, 4× falloff, 4× light position, ramp.
- About 130–170 scalar ALU operations, including 2 normalises per light (one of them loop-invariant) and `length` plus `normalize` on the same vector.
- The loop already has a constant bound (`N_LIGHTS 4`), and GLES2 drivers generally unroll that themselves.

| # | Change | Output | Effort |
|---|---|---|---|
| 1 | Hoist `Falloff` fetch and `N = normalize(NormalMap*2-1)` out of the loop | Identical | S |
| 2 | `float len = length(LightDir); L = LightDir/len; D = len*Zoom;` (one sqrt) | Identical | S |
| 3 | Delete `AmbientColor` line and `LightColor` | Identical | S |
| 4 | Light positions and falloffs as uniforms (§4.2) | Fixes bugs; 12 → 4 fetches | M |
| 5 | Precompute `InvResolution` and aspect on CPU | Identical | S |
| 6 | One program for map and sprites | Identical | S |
| 7 | `uniform int ActiveLights` (or zero-weight sentinels) to skip empty slots | ~identical (removes faint ghost light) | S |
| 8 | Replace ramp texture lookup with 4 threshold uniforms (the `STEP_A..D` defines already hint at this) | Identical *if* thresholds match `drawColorRamp` | M |
| 9 | `highp` for `vTexCoord` behind `GL_FRAGMENT_PRECISION_HIGH`: 2048² atlas texels are ≈ the fp16 step size in [0.5,1), so mediump UVs can hit the neighbouring texel on fp16-mediump GPUs | Fixes possible 1-texel errors | S, device-test |
| 10 | Manual unroll | Usually nothing; benchmark before adopting | S |

**Not recommended:** rendering the light at lower resolution. It changes the look, conflicts with the pixel-art rules, and adds a pass.

**Expected result:** about 12 → 4 fetches and roughly half the ALU work. These are estimates; measure on a phone with GPU profiling, or at least by frame time.

### 4.4 Other render costs (Android)

- **Chunk caches are 1024² RGBA8888 FBOs, 4 MiB each.** About 9–12 are visible on a portrait phone, so roughly 36–48 MiB.
  - They're **disposed as soon as they leave view** and rebuilt when they come back. Walking back and forth across a chunk boundary means repeated allocation and redraw, i.e. stutter.
  - `CACHE_TOTAL_TARGET=32` allows up to 32 chunk re-renders in one frame.
  - Fix: keep an LRU of chunk buffers with a byte budget, and rebuild at most N per frame.
  - Also fix `SpriteCacheNiz.dispose()`, which re-finds the same set bit in a loop.
- **The palette is rebuilt 3× per frame**, `setUniformsNew` runs 2× per frame, and there are about 25–35 batch begin/end cycles and 6–8 FBO binds per frame.
  - Keep the tile palette and the player palette as two separate rows or textures instead of rewriting them.
  - Build light data once per frame.
- **The `batch` used for UI has a capacity of 50**, so it flushes every 50 sprites.
- **`glEnable(GL_BLEND)` runs every frame** on top of `batch.enableBlending()`. `isKeyPressed(P)` is polled for each map every frame.
- **Per-frame allocation:**
  - the HUD string, `String.format` and `ActionList.toString()` (`GameInstance.java:586-624`), all built even when you don't need them;
  - `Family.one(Player.class).get()` every frame;
  - for-each over `ImmutableArray` in `RoomSystem` and `LineBatchSystem`;
  - per-tick `Gdx.app.log` in `APlace.update`, `AGibStatic.update` and `PathfindingSystem`.
- **The simulation tick is 1/256 s**, so about 4 ticks per frame at 60 fps and up to about 25 on a stall (`accum` is clamped at 0.1 s).
  - Each tick runs pathfinding searches plus up to 300 node rebuilds per map, so a slow frame makes the next one slower.
  - Consider a tick cap per frame, and time-slicing path rebuilds.
- **The "worker thread" never runs anything.** `WorkerSystem.setLinear` has no callers, so world generation, loading and saving all run on the render thread, one action step per frame. That's simpler and thread-safe, which is good, but the `WorkerThread` still starts as a non-daemon thread that is never stopped. Either delete the threaded path or design locking before enabling it.
- **Android lifecycle:**
  - `pause()`/`resume()` are empty. Save on pause (B1).
  - Pixmap-backed textures (`Animations.java:199/222`, `SpriteAnimationSystem.java:121/126`, color pickers) won't come back after a GL context loss unless they're managed. Test by backgrounding the app.
  - `roomslist.t` uses backslash paths (`rooms\med5x5.json`), and `RoomCatalogSystem` silently skips missing files. That may silently drop rooms on Android. 🔶

### 4.5 Pixel snapping: leave it alone, and protect it

All three reviewers agree that the integer casts are deliberate and shouldn't be changed. To keep them safe:
1. **Tag every site** with a searchable comment, e.g. `// PIXEL-SNAP: camera grid` (full list in Appendix A).
2. **Don't add a shared `snap()` helper unless the operation order is identical everywhere.**
   - `(int)` rounds toward zero, while `floor` rounds down. They differ for negative coordinates.
   - Snapping before vs after a guide or layer offset changes how body, equipment and tiles line up by one pixel.
   - A helper would hide those differences.
3. **Lock it down with golden-image tests** (§7) before touching anything in `CameraSystem`, `SpriteAnimationSystem`, `BufferEndSystem`, `ParallaxBackgroundSystem` or `SpriteCacheNiz`:
   - a slow camera pan;
   - left- and right-facing layered characters;
   - negative world coordinates;
   - odd window sizes;
   - an off-centre light at zoom 1, 2 and 3.
4. **Known oddities** (note them; don't fix them yet):
   - The menu/drag-branch camera snaps x but not y (`CameraSystem.java:137`).
   - `SpriteAnimationSystem.java:352` hard-codes `16f` instead of `Main.PPM`.
   - `MapRenderSystem.java:219-225` casts before dividing, so the division is integer division.

---

## 5. Engine and action system

- **`EngineNiz` is a near-total rewrite of Ashley 1.6.0's `Engine`** (the brief said 1.7; the build uses 1.6.0), subclassing it.
  - It duplicates all of the parent's state.
  - It silently ignores the priority overloads of `addEntityListener`. Nothing calls them today.
  - It lacks `try/finally` (B16).
  - It depends on game classes.
  - It's worth keeping, but give it a short comment explaining how it differs from stock Ashley: the RenderSystem split, pooling, `addEntityNoID`, deferred operations.
- **System order is undocumented and load-bearing.**
  - Every system has priority 0 except the progress bar, so update order is simply the order they're added in the 30-step loader.
  - Hidden dependencies: actions see the *previous* tick's collisions; `PathfindingUpdateSystem` needs `PathfindingSystem` and `MapSystem` already added; `WorkerSystem.progressSys` is set by `ProgressBarSystem.addedToEngine`.
  - Write the order down as named phases: input → actions → physics/collision → world → zoom/camera → render → HUD.
- **Action system** (a per-entity linked list with a lane bitmask; a nice design):
  - **It's driven by two clocks.** The fixed tick runs `update()`, and every frame runs `updateRender()`. Both advance `currentTime`. `AUseInventory.updateRender` even calls `update(0f)`. Move all game-state changes onto the tick and keep `updateRender` for presentation only.
  - **The delay heap is dead code.** `delay()` has no callers. It also has latent bugs: it isn't cleaned up on `remove`/`clear`, it's added with a default value, and it uses mixed clocks.
  - **`clear()` and `remove(Class)` skip `onEnd()`**, so progress bars and marker entities leak once anyone calls them.
  - **`Action.reset()` only resets `first`.**
  - Plus the empty-list throws (B11) and the inverted type check (B12).
- **Per-frame world logic in "render" systems.** `OverworldSystem` re-adds components every frame in `changeZLevel` (`:606-609`), and `RoomSystem` notifies every frame.

---

## 6. Deferred: animation frames and the layered sprite builder

You asked to leave these alone for now. This is a record of what the later refactor should look like, so it's ready when the assets are re-exported.

**Today:**
- `Animations` hard-codes strip offsets and lengths, e.g. `piles` at `index+12288`, `TOTAL_ANIMS=19`, `GENERIC_LAYER_*`, `TOTAL_GUIDED_LAYERS=12`.
- `AnimationCommand` indexes frames from those offsets.
- `RaceSystem` builds the limb and guide layer stack from integer constants.
- There are two hash schemes: `Data.hash` (which records strings) and the raw `"stand".hashCode()` in `AnimSet`.
- `Animations` is entirely static, mutable global state.

**Target (when the art repo is re-exported):**
- The export tool writes **metadata** next to the atlas, e.g. JSON:
  - named clips, each an ordered list of frame region names (not offsets);
  - per-frame attachment points or guides;
  - layer definitions, i.e. which limb, draw order, which guide it follows and which equipment slot can override it.
- **The code builds animations from that metadata**:
  - `AnimationLibrary`: an instance, not statics, loaded by `Assets`;
  - `LayerStackBuilder`: race + equipment → ordered layer list;
  - typed IDs (`ClipId`, `LayerId`) instead of bare ints.

**Test harness to build *before* switching** (it's cheap, and it's what makes the refactor safe):
1. **Frame-index snapshots.** A headless test that, for every race × pose/clip × facing × a few frame times × representative equipment, records `(clip, frameIndex, atlasRegionName, layer order, guide source, offsets)` to a text file. Check the file into git. After the refactor, the new pipeline must produce identical rows. Mapping offsets to region names gives you a direct translation table.
2. **Golden images.** For the same matrix, render the assembled character into an FBO and compare pixel for pixel (exact match, no tolerance, because the art is pixel-exact). The debug bridge can already take screenshots. A small "pose viewer" debug screen would make this deterministic.
3. Only switch once both pass.

---

## 7. Testing strategy (there is none today)

| Layer | Tool | Covers |
|---|---|---|
| Simulation unit/integration | JUnit 5 in `core` test source set, plus `gdx-backend-headless:1.9.9` (and the box2d natives if needed). `GameInstance` needs a GL-free entry point for this (§3.3). | `ActionList` semantics (B11, B12, clocks), entity recipes (component sets and values), pooling round-trips (B3), save/load with fixture worlds (B1, B9), command → event flows (§2), fixed-step replay at 30, 60 and 120 fps. |
| Golden images | The existing **debug bridge** (`run-game` skill): pause, step, screenshot, then exact compare against PNGs in `test-golden/` | Pixel snapping (§4.5), lighting and zoom (B4, B5), shader optimisations (§4.3), character layering (§6). |
| Android smoke | `./gradlew android:assembleDebug` plus a manual or scripted run on a device | Precision, context loss, pause/resume save, performance numbers. |

Start with **the golden-image set plus three headless tests**: ActionList, save round-trip and pickup. That's enough to make the first refactors safe.

---

## 8. Roadmap

| Phase | Work | Gate |
|---|---|---|
| **1. Quick fixes** | B1, B2, B3, B11–B17. Gate debug HUD and per-tick logs. Delete dead code and assets (§3.5) in small commits. | Builds on desktop and Android; manual play-through. |
| **2. Safety net** | Golden-image capture via the bridge. JUnit and the headless backend. First 3 sim tests. | Baselines checked in. |
| **3. Lighting** | B4 (camera), B5/B6 (data path → uniforms). Look at it and approve. Re-capture golden images. Then shader optimisations 1–3, 5–7, plus FBO and resource ownership (B10) and chunk LRU. | Golden images match the approved look; measured frame-time win on a phone. |
| **4. Observer → commands/events** | §2.3 steps 0–6, one feature per PR, starting with doors and then inventory/belt (which also fixes B7, B9). | Before/after bridge scripts match. |
| **5. Entities and bootstrap** | `EntityFactory` recipes (§3.2), `GameInstance` split (§3.3), named system phases, package moves (§3.4). | Recipe snapshots; old saves still load. |
| **6. Actions** | One clock, lifecycle contract, pooling decision (§5). | Replay tests. |
| **Later** | Asset re-export, animation metadata and layer builder (§6). Optionally zoom-out-shows-more-world (§4.1). | Frame-index snapshots plus golden images. |

---

## 9. Notes on the reviews themselves

- Codex and the Claude rendering pass independently reached the same zoom diagnosis and the same shader indexing bugs, which makes both high-confidence.
- My first guess at the zoom bug ("the `Zoom` uniform ignores camera zoom") was **wrong**. Because the FBO is always rendered at zoom 1, the uniform is *supposed* to ignore camera zoom. The real problem is which camera the lights are projected through.
- One pass claimed the `WorkerThread` runs map generation. It doesn't: `setLinear` is never called, so `linear` stays true and everything runs on the render thread. I verified this.
- Antigravity's review didn't finish (stopped for low memory). It can be re-run later if you want a third opinion.

---

## Appendix A — Pixel-snapping sites (do not change without golden-image tests)

**Camera grid**
- `system/CameraSystem.java:137` (x only), `:154`, `:161`

**Blit and FBO**
- `system/BufferEndSystem.java:110-111`
- `system/BufferStartSystem.java:121,125`

**Sprites (×16, then truncate)**
- `system/SpriteAnimationSystem.java:352-354`, `:381`, `:418`, `:439`, `:457`, `:480`
- `AutoGibSystem.java:240`

**Map tiles and chunks**
- `system/MapRenderSystem.java:211,213,219-231`
- `anim/SpriteCacheNiz.java:162-166,217-223`

**Parallax**
- `system/ParallaxBackgroundSystem.java:221,233,236,239-240,246,261,263,273,277-278,289,294-295,326,335-341,451-453,522,530`

**Editor grid**
- `system/DragBlockSystem.java:54`
- `system/RoomSystem.java:68-71`

**World and chunk keys**
- `system/OverworldSystem.java:122,180,313,323,431-446,500`

**Input**
- `GameInstance.java:215-216`

**Layer encoding**
- `SpriteAnimationSystem.java:99` (the half-texel `(i+.5)/128`, which the shader's layer decode needs)
- `MapRenderSystem.java:432-456` (8-bit light data)
