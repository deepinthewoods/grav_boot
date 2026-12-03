# Code Review - grav_boot

Date: 2026-02-04

## Findings (ordered by severity)
1) **Destructive world data deletion on startup**: `Main.create()` deletes the entire worlds directory every launch, which wipes saved worlds and prevents persistence. This is data loss in any non-dev run. See `core/src/com/niz/Main.java:28`.
2) **`newGame` parameter is ignored due to shadowing**: `GameInstance.create(boolean headless, boolean newGame)` immediately redeclares `boolean newGame = true;`, so callers can never start an existing game flow. This makes the parameter misleading and blocks save/load pathways. See `core/src/com/niz/GameInstance.java:122` and `core/src/com/niz/GameInstance.java:363`.
3) **Potential null batch in AutoGibSystem**: `leftBatch` is declared but never initialized, yet it is passed to `AutoGibSystem` and used without a null check. This will throw when the system tries to pick `leftBatch`. See `core/src/com/niz/GameInstance.java:109`, `core/src/com/niz/GameInstance.java:321`, and `core/src/com/badlogic/gdx/graphics/g2d/AutoGibSystem.java:243`.
4) **Resource leaks on disposal**: `GameInstance.dispose()` only disposes `atlas` and `uiAtlas`, leaving `logo`, `playerAtlas`, `font`, `skin`, `stage`, `shapeR`, and multiple `SpriteBatchN` instances undisposed. On desktop this is a gradual leak; on mobile it will crash or force GC/GL errors. See resource allocations in `core/src/com/niz/GameInstance.java:128`, `core/src/com/niz/GameInstance.java:132`, `core/src/com/niz/GameInstance.java:153`, `core/src/com/niz/GameInstance.java:155`, `core/src/com/niz/GameInstance.java:161`, `core/src/com/niz/GameInstance.java:171`, `core/src/com/niz/GameInstance.java:175`, `core/src/com/niz/GameInstance.java:176`, `core/src/com/niz/GameInstance.java:177`, `core/src/com/niz/GameInstance.java:300`, and disposal in `core/src/com/niz/GameInstance.java:484`.
5) **Unsafe multi-threaded mutation of ECS state**: `WorkerThread` runs `ActionList.update()` off the main thread and those actions can touch components, engine state, and GDX APIs. This risks race conditions and platform-specific crashes (especially on Android). See `core/src/com/niz/system/WorkerSystem.java:38`, `core/src/com/niz/system/WorkerSystem.java:102`, `core/src/com/niz/system/WorkerThread.java:38`, and `core/src/com/niz/action/ActionList.java:31`.
6) **Hash collisions in string-based IDs**: `Data.hash()` uses `String.hashCode()` as an ID for animations, guides, and subjects. Collisions are rare but catastrophic (wrong animation/guide, subject routing). There is no collision detection beyond storing one value per hash. See `core/src/com/niz/Data.java:58` and downstream usage like `core/src/com/badlogic/ashley/core/EngineNiz.java:772`.

## Architectural Improvements
- **Introduce a deterministic boot pipeline**: `GameInstance.create()` mixes asset loading, ECS construction, UI setup, and world initialization in one long `ProgressAction` switch. Split into explicit phases/classes (e.g., `AssetBootstrap`, `EcsBootstrap`, `UiBootstrap`, `WorldBootstrap`) so state boundaries are clear and testable. This also removes the giant `switch` with hard-coded step numbers. See `core/src/com/niz/GameInstance.java:145` onward for the current sequencing.
- **Centralize asset lifecycle**: Move all texture/atlas/font creation to an `AssetManager`-backed registry that owns disposal. This makes assets discoverable and reduces missing dispose bugs. It also allows async loading in a thread-safe way for desktop/mobile.
- **Formalize system ordering**: Use a dedicated system registry that declares order dependencies instead of ad-hoc `addSystem` calls. A single list (or config) makes it easier to reason about update/render order and to test changes.
- **Replace `Data.hash()` with stable IDs**: Use a `String`-to-incrementing-ID map or enum-style registry for animation/guide IDs. If you must hash, store and verify collisions at runtime (hash + string) and fail loudly.
- **Isolate threading with explicit handoff**: Limit background work to pure data generation (no ECS mutation). Push results to a thread-safe queue and apply to the engine on the main thread. This reduces concurrency hazards and makes behavior consistent across platforms.
- **Separate ?simulation? vs ?presentation? state**: Currently rendering logic reaches into gameplay state from inside `GameInstance.render()`. Consider moving HUD/debug rendering into a system that reads snapshot state to keep gameplay updates deterministic.

## Performance Optimizations
- **Cache frequently accessed systems/components**: Repeated `engine.getSystem(...)` and `engine.getEntitiesFor(...)` calls inside render loops add overhead. Cache these references once during setup and update them on system add/remove.
- **Reduce batch count and state changes**: Multiple `SpriteBatchN` instances are used simultaneously. Where possible, combine into fewer batches and use `SpriteCache` for static content to cut draw calls and shader switches.
- **Avoid per-frame allocations in hot paths**: Some loops allocate iterators or temporary arrays. Audit `ActionList`, `InputSystem`, and the render loop for allocations (especially on Android) and use pooled iterators/arrays where possible.
- **Asset atlas consistency**: Some textures are still loaded directly (`logo`, `blanknormaltexture.png`). Pull these into atlases to reduce texture binds and to simplify disposal.

## Testing and Tooling Gaps
- **No automated tests**: There are no unit/integration tests for ECS systems, serialization, or map generation. Add a minimal test harness for `ActionList`, serialization (`Kryo`), and map generation consistency.
- **No headless CI**: A headless desktop test that runs a few frames and asserts no exceptions would catch the most common regressions quickly.
- **Static analysis/lint**: Consider enabling SpotBugs/Error Prone (desktop/core) and Android Lint rules to surface nullability and threading issues early.

## Quick Wins (Low-risk refactors)
- Use the `newGame` parameter and remove the shadowing local variable.
- Initialize `leftBatch` or guard against null in `AutoGibSystem`.
- Dispose all disposable graphics resources in `GameInstance.dispose()`.
- Replace `Data.hash()` with a collision-safe ID scheme (or add runtime collision checks).

---
If you want, I can prioritize these into a phased roadmap (stability first, then architecture, then perf), or produce a test plan for the core systems.
