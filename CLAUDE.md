# Grav Boot

libGDX **1.9.9** game (LWJGL2 desktop backend, Ashley ECS, box2d). Check APIs against 1.9.9 — many newer libGDX methods don't exist here.

- `core/` — all game code (`com.niz`). `desktop/` — launcher + debug bridge. `android/assets/` — assets (also the desktop working dir).
- **Targets: Android and desktop.** Game changes must keep working on Android, so keep `core/` free of desktop-only APIs (AWT, `java.nio.file`, LWJGL, etc.). iOS and html modules are legacy and not built.
- The debug bridge (below) is desktop-only by design; it doesn't need an Android equivalent.
- Compile checks: `./gradlew desktop:classes` and `./gradlew android:assembleDebug`.
- Tests: `./gradlew core:test` (headless JUnit in `core/test/`, incl. recipe snapshots and 30/60/120 fps action replays). Golden images: `python tools/golden.py check` (pixel-exact, ~90 s; `capture` re-baselines `test-golden/` — only after a deliberate visual change; `--dir DIR` writes or checks candidate images elsewhere, e.g. `build/golden-candidates/`).
- Packages under `com.niz`: `app` (Main, Bootstrap, GameLoop, WorldSession…), `game` (component, system, action.core/impl, entity, commands, events, view), `world`, `render`, `ui`, `util`. UI talks to the game only through `game.commands` / `game.events` / `game.view` (enforced by `UiDependencyTest`). System update order lives in `SystemPhases`.
- Old saves don't need to keep loading; don't add save-compat code.
- **World = spaces** (`world.map.Space`): the streamed `SURFACE` (128² chunks, 64×8), one `DUNGEON(id, level)` (a single 256² chunk) at a time, and the never-saved `MENU` box. New games start on the surface; surface doors (`ENTER_DUNGEON`) lead to per-id dungeons. See `docs/OVERWORLD_PLAN.md`.
- **Save layout** (`world NNNNN/`): `player.e` (players + current space + surface return point), `surface/c_<cx>_<cy>.map|.ent`, `dungeon_<id>/level_<z>/c_0_0.map|.ent`. A chunk is generated only when its `.map` is missing; `ChunkIO` owns the formats.
- **World jobs** (`WorldJob`: generate/load/save a chunk) compute on one worker thread, driven by `WorkerSystem`; `prepare`/`commit` and everything touching the engine, pools or GL stay on the main thread. Synchronous mode (inline, one job per frame) is used by tests and golden runs (`Simulation.headless(..., threaded)`, `Main.threadedWorldJobs`); `-Dworld.sync=true` does the same for `desktop:run` (`JAVA_TOOL_OPTIONS=-Dworld.sync=true`), `-Dworld.jobDelayMs=300` slows jobs to force stalls. Don't do file I/O or generation on the main thread.
- **Chunk buffer guard**: if any chunk in the 3×3 around a player is not ready, `OverworldSystem` sets `GameLoopState.worldStalled`; `FixedStep` then holds the fixed ticks (rendering, UI and world jobs keep going), those chunks jump the job queue, and the UI shows a spinner after 150 ms (`GameEvents.worldStalled`).

## Running and seeing the game

Use the `run-game` skill (`.claude/skills/run-game/SKILL.md`): `desktop:run` starts an in-game HTTP debug bridge on `127.0.0.1:7777` for screenshots, UI tree, input injection and pause/step. Use it to verify changes in the real game. Prefer it over computer-use, since it works while the user is at the PC.

## Gotcha: world saves churn git

`android/assets/DungeonPunch/` (worlds, prefs) is partly tracked. The game no longer wipes worlds on startup (unless `Main.DEV_WIPE_WORLDS_ON_START`), but playing via `desktop:run` still writes new `world NNNNN/` folders and prefs there: `git restore` / trash them afterwards unless the user wants them committed. Golden runs use a scratch copy under `build/golden/runs/` and don't touch it. Playing also writes the chunk files (`surface/`, `dungeon_*/`, ~130 KB per chunk) into `android/assets/DungeonPunch/_worlds/world NNNNN/`: a long walk adds tens of MB, so trash the world folder when done.
