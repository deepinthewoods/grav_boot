# Overworld, streamed chunks, dungeons, threaded world jobs

Status: plan agreed with the user on 2026-12-04. Implemented in phases (below); each phase must leave
`./gradlew core:test`, `./gradlew desktop:classes` and `./gradlew android:assembleDebug` green.

## Goals (user requirements)

- A **surface overworld** built from simplex noise. It streams in as you move: keep chunks loaded around the player.
- **Caves** in the surface world, also simplex-based.
- The **parallax background** previews the surface. It already samples `getHeight(x, layer, factor)`. Layer 0 must stay
  *exactly* the terrain height the surface generator uses.
- **Many dungeons.** Many doors on the surface each lead to a *different* dungeon. Today's room-based
  `AAgentBuildMap` levels are the dungeon generator.
- **Everything persists.** Every modified block, on the surface and in every dungeon level, is saved and reloaded.
  Nothing regenerates once it has been generated.
- **Pathfinding works on the surface from day one**, across chunk borders.
- **World jobs run on a background thread.** That covers generation, map load/save and entity file I/O. Anything that
  touches the Ashley engine, its pools or GL stays on the main thread.
- Android and desktop both. Keep `core/` free of desktop-only APIs. `java.util.concurrent` is fine.
- Old saves don't need to load. Don't add compat code.

## Concepts

### Spaces

The world is a set of separate *spaces*. Only one is active at a time, and coordinates in different spaces are
unrelated.

| Space | Chunk size | Bounds (chunks) | Generator | Folder in world dir |
|---|---|---|---|---|
| `MENU` (character select stone box) | 256×256 | 1×1 | hand-built (`setForNewGameScreen`) | never saved |
| `SURFACE` | 128×128 | `SURFACE_CHUNKS_X = 64` × `SURFACE_CHUNKS_Y = 8` (8192×1024 tiles) | `SurfaceGenerator` | `surface/` |
| `DUNGEON(id, level)` | 256×256 | 1×1 | `AAgentBuildMap` (+ entity gen) | `dungeon_<id>/level_<z>/` |

- **Coordinates stay non-negative.** Many systems use `(int)` truncation, so negative coordinates are a bug farm. The
  surface spawn column is the middle of the world (chunk x = 32).
- **Outside the space bounds, or in an unloaded chunk, the block value is the space's `outsideBlock`.**
  - Surface: `Blocks.STONE`, solid. Nothing walks or falls into unloaded terrain, and the pathfinder treats it as a wall.
  - Dungeon and menu: `0`, which keeps today's behaviour.
- **Each space has a `heightBase`, so `getHeight` (and therefore the parallax) works in both modes.**
  - Dungeon: keeps today's formula and base (`noise·16 + 16 + 220`, layer = dungeon level as today), so dungeon visuals
    and parallax don't change.
  - Surface: uses `SURFACE_BASE` (≈ 800). Add a second, larger-scale noise octave for more interesting terrain. Keep it
    a single pure function of `(x, layer, factor)` so the parallax still previews the terrain.
  - Remove `LayerData`. Its heights are computed but never used, and its `lerp` is wrong.

### Chunks

- **Key:** `long key = ((long)cx << 32) | (cy & 0xffffffffL)`.
- **State per key:** `GENERATING | LOADING | LOADED | SAVING`. Replace the `Bits` arrays with a `LongMap`.
- **Streaming:**
  - Load radius: ±2 chunks horizontally and ±1 vertically around each *focus point*.
  - Unload radius: load radius + 1 (hysteresis).
  - The focus point is the player's position, or the player's pending placement target while it is being placed (see
    Transitions).
- **Unload:**
  1. Detach the chunk.
  2. Detach the non-player entities in its rectangle (`[x0, x1) × [y0, y1)`, inclusive low edge; today it uses `>`).
  3. Queue a SAVE job.
- **Reloading a chunk that is still SAVING:** the load waits until the save commits.
- **`OverworldSystem.getMapFor(x, y)`:** chunk lookup by key. Fix the current modulo bug.
- **`Map.get(x, y)` outside its own rectangle:** delegate to `MapSystem`/overworld lookup instead of returning 0. Return
  the space's `outsideBlock` when no chunk is loaded there. `set` already delegates.
- **`Map.dirtyPath`/`dirtyDestroyed`:** size them per map (`width*height`), not by global constants.

### Persistence (all files under the world folder)

- **`player.e`:** players, then the *location*:
  - space kind
  - dungeon id
  - level
  - surface return position (x, y): where to put the player when they leave the dungeon
- **`surface/c_<cx>_<cy>.map` and `.ent`; `dungeon_<id>/level_<z>/c_0_0.map` and `.ent`.**
  - Map files start with a header: magic, version, width, height. Then `tiles` and `backTiles`.
  - Entity files use the existing per-entity Kryo record format (`ASaveEntities.writeEntity` / `EntityRestorer.read`).
  - Write to `*.tmp` and then move, as `player.e` already does.
- **A chunk is generated only when its `.map` file does not exist.** Otherwise it is loaded, together with its `.ent`.
- **When to save:**
  - on chunk unload
  - when leaving a space (all loaded chunks of the old space are saved before the new space loads)
  - on `GameInstance.pause()` / `dispose()`. `WorldSession.save()` must flush pending jobs and save all loaded chunks
    *synchronously*, then `player.e`.

### Dungeons

- **Ids:**
  - Each surface chunk *column* `cx` can contain at most one dungeon entrance, and its id is `cx`.
  - Whether a column has an entrance is a deterministic hash of `(worldSeed, cx)`, roughly one column in three.
  - The spawn column always has one, a few tiles from the spawn point.
  - The entrance is a `Door` entity created by the surface generator *on the surface* of that column. It is created
    only when the column's surface chunk is first generated; after that it persists in the chunk's `.ent` file. Flatten
    a small platform under it.
- **Seeds:** `dungeonSeed = mix(worldSeed, id)` and `levelSeed = mix(dungeonSeed, level)`.
  - `AAgentBuildMap` and `AGenerateEntities` must use only a `Random` seeded from `levelSeed`, plus the room catalog.
  - Remove the global `MathUtils.random(10000)` draw (`AAgentBuildMap:883`) and `MathUtils.random` in
    `AGenerateEntities`.
- **Room sets per level:** unchanged for now (`WorldDefinition.*Rooms[level]`, levels 0..2).
- **Sky carve:** the dungeon generator's sky carve keeps using the *dungeon* `getHeight`.
- **Door kinds.** Replace `Door.nextZLevel` with a `kind` and parameters:
  - `TELEPORT(endPoint)`: today's in-level doors.
  - `ENTER_DUNGEON(dungeonId)`: surface → `DUNGEON(id, 0)`, arriving at that level's top arrival point.
  - `LEVEL_DOWN`: level z → z+1, arriving at the top arrival point. This is today's level exit.
  - `LEVEL_UP`: level z → z−1, arriving at the *bottom* arrival point of z−1 (next to its LEVEL_DOWN door).
    - Placed next to the top arrival point of every level with z > 0.
  - `TO_SURFACE`: level 0 → surface, arriving at the stored surface return position.
    - Placed next to the top arrival point of level 0.
- **Arrival points:** use the existing, currently unused, `LevelEntrance.index` / `PlaceAtStartPoint.index`.
  - index 0 = top arrival point (today's level entrance).
  - index 1 = bottom arrival point, spawned next to the LEVEL_DOWN door.

### Transitions

- **Entry point:** `OverworldSystem.travel(Location destination, Arrival arrival)` replaces `changeZLevel`. It:
  1. saves and unloads every chunk of the current space (queued jobs)
  2. switches the active space
  3. adds a `PlaceAtStartPoint` to the player, with either an arrival index or an explicit target `(x, y)`
- **Placement:** `PlaceAtStartSystem` places the player once the chunk containing the target is LOADED.
  - Explicit target: used for the surface.
  - LevelEntrance index: used for dungeons.
  - It must not depend on "all workers idle", because surface streaming never goes idle for long.
- **New game:** after character select, the player enters the `SURFACE` at the spawn column, on top of the terrain
  (explicit target = `(spawnX, surfaceHeight(spawnX) + 2)`).
- **Restored game:** enter the space stored in `player.e`, then place the player at their saved position. Load the
  chunks around it first.
- **Parallax:**
  - Surface: start layer 0.
  - Dungeon: today's behaviour (start layer = level).
  - It reads the active space's `getHeight`.

### Pathfinding (window graph)

- **The graph only covers what is loaded.** `PathGraph` becomes a fixed pool of *slots*, one per 128×128 cell, mapped
  by cell coordinates.
  - Slot index: `(cellX mod SX) + (cellY mod SY)·SX`, with `SX = 8`, `SY = 6`. Live chunks must never collide in a
    slot; the load and unload radii above guarantee that.
  - Node index: `slot·128² + lx + ly·128`. `getNodeCount()` is constant, so `AStar.nodeRecords` keeps working.
  - Each `PathNode` stores **world** `x`, `y`.
  - `getNode(wx, wy)` returns null unless the slot is currently owned by that cell.
- **Memory:**
  - `PathNode` objects are created on a slot's first activation and reused.
  - `connections` is allocated lazily, because most underground nodes are solid and never get connections.
- **Activation:**
  - A map activates every cell it covers when it is attached; a 256² dungeon or menu map covers 2×2 cells.
  - Detaching deactivates its cells:
    1. Clear the cell's nodes' connections.
    2. Immediately remove the connections from nodes in the neighbouring cells' border strips that point *into* the
       deactivated cell. Node objects get reused, so a stale connection would point at a different place.
    3. Re-dirty those border strips.
  - Attaching a map also re-dirties the border strips of already-loaded neighbours.
  - Strip width = the max horizontal jump reach from `setJumpPaths` + 3. Height covers the max up/down reach.
- **`PathfindingUpdateSystem`:**
  - Decode dirty indices with the *map's* width plus its offset.
  - Read blocks through the world lookup, which handles cross-chunk reads and treats unloaded or outside as solid.
  - Replace the `x != 0` / `x != W-1` / `y != 0` edge checks with "the target node exists".
- **Block edits mark paths dirty.** `Map.set`/`setBG` (and liquids, if they change solidity) mark a world rectangle
  around the changed tile dirty, through `MapSystem.markPathDirty(x0, y0, x1, y1)`: ± horizontal jump reach, up/down
  reach. Today nothing re-dirties paths after an edit, so the graph goes stale.
- **Users today:** the player's click-to-move (`InputRouter` → `requestPath`) and mobs via `AWaitForPath`. Verify on the
  surface with click-to-move across a chunk border.

### Threaded world jobs

```java
interface WorldJob {
    void prepare();   // main thread: gather inputs (room catalog lookups, entity detach, Data.hash, ...)
    void compute();   // worker thread: pure work on objects nobody else touches; file I/O
    void commit();    // main thread: create/publish entities, attach map, free pooled objects, bookkeeping
    float progress(); // volatile, read by ProgressBarSystem on the main thread
}
```

- **Queue:** `WorkerSystem` keeps its existing main-thread ActionList queue, which `Bootstrap` and `Animations` use and
  which needs GL. Add a `WorldJob` queue:
  - `prepare` runs when the job is submitted.
  - `compute` runs on a single-thread daemon `ExecutorService`. One thread keeps file operations ordered per chunk.
  - `commit` runs in `WorkerSystem.update` for completed jobs, in submission order.
  - The executor is shut down in `dispose`.
- **Synchronous mode** (`WorkerSystem.threaded = false`): `prepare`, `compute` and `commit` run inline in `update`, one
  job per frame.
  - Used by headless tests, golden runs (determinism) and `saveAllNow`.
  - Desktop `desktop:run` (non-golden) and Android use threaded mode.
- **Compute-side rules:**
  - No `engine.*`
  - no `EntityFactory.*`
  - no `Pools`/`Data.*Pool` (except the thread-safe `Data.kryoPool`)
  - no `MathUtils.random`: use the job's own `Random`
  - no `Data.hash`
  - no `getSystem`
  - no `Gdx.app.log`. Collect messages, or keep logging out of compute.
  - Entity spawns during generation are recorded as plain spawn records (kind, x, y, params) and executed in `commit`.
- **Job types:**
  - **Surface generate:** compute fills the tiles and returns spawn records (the dungeon entrance door). Commit attaches
    the map and spawns the records.
  - **Dungeon generate:** a refactor of `AAgentBuildMap` and `AGenerateEntities` into one job.
    - The room catalog lookups move to `prepare`.
    - `RoomEntry` objects are plain `new`, not `Pools`.
    - The progress bar reads `progress()`.
    - Spawn records cover the room markers, doors, level entrances and exits, and spawn markers.
    - `map.defs` is `MapSystem.defs`, which is static.
    - The `RoomDefinition` spawn in the room-editor path stays in `commit`.
  - **Load:**
    - compute reads the `.map` file into a fresh `Map` and reads the `.ent` file bytes
    - commit deserializes the entities (`EntityRestorer.read` uses engine pools, so it must run on the main thread),
      attaches the map and publishes the entities
  - **Save:**
    - prepare detaches the map and entities from the engine
    - compute writes the `.map` file and Kryo-writes the detached entities, which nobody else references any more
    - commit frees the entities and the `Map` back to the engine pools and clears the SAVING state

#### As built (Phase 4)

- `WorldJob` has a fifth method, `failed(Throwable)`: if `compute` throws, the main thread logs it and calls `failed`
  instead of `commit` (a chunk job hands its map back and the chunk is requested again after 120 updates; a save still
  frees what it holds). `ChunkTicket.cancelled` is volatile so a computing job can stop early; the commit of a
  cancelled job drops the chunk.
- `WorkerSystem.submit(job)` runs `prepare`; the job is handed to the worker thread at the next `update`, not at
  submission, because a job is usually submitted from inside an engine update, before the engine has applied the entity
  removals the save job's `prepare` queued. One job commits per update. `WorkerSystem.setThreaded` chooses the mode:
  `Main.threadedWorldJobs` (true; the desktop golden runner and `-Dworld.sync=true` clear it) for the game,
  `Simulation.headless(assets, definition, threaded)` (default false) for tests.
- Jobs: `SurfaceChunkJob`, `DungeonLevelJob` (with the pure `DungeonGenerator`), `LoadChunkJob`, `SaveChunkJob`. A chunk's
  map, entities and spawn records now all land in one commit, so there is no half-built chunk any more.
- Thread-safety rules the generator relies on: libGDX `Array.sort` shares a static sorter (the generator sorts with
  `Arrays.sort`), `RoomEntry.overlaps` no longer uses shared scratch points, and `ChunkIO.init()` resolves the Ashley
  component mappers on the main thread (Ashley keeps component types in a plain static map).

#### As built (Phase 5: buffer guard, restore fixes)

- **Chunk buffer guard.** `OverworldSystem.updateStall` (a frame system, so it runs every render pass) takes the 3x3 chunks
  around each player's chunk (or around its placement target while it waits to be placed), clamped to the space. If any is
  not ready (attached, entities published) it sets `GameLoopState.worldStalled` and dispatches `GameEvents.worldStalled`
  (`Signal<Boolean>`, on change only). `FixedStep` (used by `GameLoop`) then runs no fixed ticks and drops the frame's time;
  rendering, the UI, `WorkerSystem` and streaming keep running, so loading continues and the simulation resumes by itself.
  The MENU space and a world without players never stall. The stall is noticed in the render pass, so the frame in which the
  player crosses into a chunk whose neighbour is missing still runs its one tick (a buffer of 128 tiles absorbs it).
  `PlaceAtStartSystem` is a fixed-tick system: a pending placement gates on its target's 3x3, which is ready before the
  placement itself can run, so the two do not deadlock.
- **Priority.** `WorldJob.urgent()` (default false): a required chunk's `ChunkTicket.urgent` is set (a chunk being saved:
  its `SaveChunkJob.prioritize()`), and the missing ones are requested urgent. The world-job thread takes the most urgent
  waiting job when it is free (one dispatch task per job), and `WorkerSystem` commits urgent finished jobs first, several
  per update within 6 ms (other jobs: one per update, in submission order). Use `WorkerSystem.drainAll` to wait: it waits on
  each job's latch now, not on a future.
- **UI.** `ui.widgets.LoadingSpinner` (a ring drawn into a texture at start-up plus a "Loading" label) listens to the event and
  shows after the stall has lasted 150 ms of UI time. `UiShell` adds it above the stage.
- **Development aid.** `Main.worldJobDelayMs` (set only by the desktop launcher from `-Dworld.jobDelayMs=N`) makes each
  threaded job sleep before computing, to force stalls.
- **Chunk requests do no file reading on the main thread.** Checking a map file's header in `requestChunk` cost 10-40 ms of
  main thread per chunk (a file open), visible as 30-65 ms frames at every chunk border while walking over saved chunks.
  Streaming now only tests that the `.map` exists; `LoadChunkJob` validates it on the worker thread and sets an unusable file
  aside as `.bad` before failing, so the retry generates the chunk afresh.
- **Restored items.** The animation of an item on the ground or in flight (`SpriteAnimation`: layers, guide, `hasStarted`)
  is runtime state, so a restored item was never drawn. `EntityRestorer.read` rebuilds it for entities with `SpriteAnimation`
  and `Item` (`initFor(Animations.itemSpinLayers[id], restRotation)`); `SpriteAnimation.restRotation` is saved and kept
  current by `AProjectile`. A projectile saved in flight now carries on flying after the restore.
- **Golden.** New game starts on the surface; `test-golden/manifest.json` has a third run with a dungeon scene
  (`/golden/enter-dungeon`, `ready placed`), and `negative-x` steps 90 frames, level with the surface at the world's left
  edge. `golden.py --dir` writes or checks candidate images elsewhere.

### Things to keep working

- **Character-select stone box (`MENU` space) and the jump probes (`APathfindingPreRun`)** keep measuring on the same
  geometry at the origin. `readyToStart` is unchanged.
- **`ZoomSystem.zoomOutMax`:** use a fixed 256-tile reference instead of the chunk constants, so `ZoomSystemTest` and
  the `light-zoom-*` golden scenes keep their limits.
- **`ActionReplayTest`:** injects a hand-made 256² map. Keep an API that does the same thing (attach a map at chunk 0 of
  a MENU/DUNGEON-like space), and keep the replay fixtures unchanged.
- **Golden images:** they *will* change, because a new game now starts on the surface. Re-capture them only after the
  user has looked at the new scenes. Consider adding one dungeon scene via a golden-only bridge route.

## Phases

1. **Spaces, chunk streaming, persistence, determinism.** Implement everything above except the surface generator, the
   window graph and threading.
   - The game still starts in dungeon level 0 (via `travel`), so the change is testable in isolation.
   - Includes: file layout and headers, save on unload/leave/pause, door kinds and arrival points, dungeon seeds,
     `Map.get` delegation, removing `LayerData`, the hard-coded 256s, the `AItemOnGround` null-safety.
2. **Surface generator and new-game flow.**
   - The new game starts on the surface.
   - Entrance doors on the surface lead to per-id dungeons; `LEVEL_UP`/`TO_SURFACE` doors lead back.
   - Parallax per space.
3. **Pathfinding window graph** and path dirtying on block edits.
4. **Threaded world jobs** (`WorldJob` + executor + synchronous mode).
5. **Verification:** new headless tests, in-game checks through the debug bridge, then a golden re-capture after the
   user signs off.

## Tests to add

- **Chunk round trip:** generate a chunk, modify blocks, unload (save) and reload; the blocks are identical and the
  entities are restored. The same for a dungeon level.
- **Determinism:** the surface chunk and dungeon level generated from the same world seed and id are identical across
  two runs. Different dungeon ids give different layouts.
- **Streaming:** move the focus point across chunk borders. Only chunks within the radius stay loaded, a chunk is never
  generated twice, and a chunk that is SAVING is not loaded until its save commits.
- **Pathfinding:** a path across a chunk border is found. After unloading a neighbour, no connection points into its
  cell. After a block edit, the affected nodes are rebuilt.
- **Threaded vs synchronous mode:** the same result for a generated and saved chunk.
