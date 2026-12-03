# Grav Boot

libGDX **1.9.9** game (LWJGL2 desktop backend, Ashley ECS, box2d). Check APIs against 1.9.9 — many newer libGDX methods don't exist here.

- `core/` — all game code (`com.niz`). `desktop/` — launcher + debug bridge. `android/assets/` — assets (also the desktop working dir).
- **Targets: Android and desktop.** Game changes must keep working on Android, so keep `core/` free of desktop-only APIs (AWT, `java.nio.file`, LWJGL, etc.). iOS and html modules are legacy and not built.
- The debug bridge (below) is desktop-only by design; it doesn't need an Android equivalent.
- Compile checks: `./gradlew desktop:classes` and `./gradlew android:assembleDebug`.
- Tests: `./gradlew core:test` (headless JUnit in `core/test/`, incl. recipe snapshots and 30/60/120 fps action replays). Golden images: `python tools/golden.py check` (pixel-exact, ~90 s; `capture` re-baselines `test-golden/` — only after a deliberate visual change).
- Packages under `com.niz`: `app` (Main, Bootstrap, GameLoop, WorldSession…), `game` (component, system, action.core/impl, entity, commands, events, view), `world`, `render`, `ui`, `util`. UI talks to the game only through `game.commands` / `game.events` / `game.view` (enforced by `UiDependencyTest`). System update order lives in `SystemPhases`.
- Old saves don't need to keep loading; don't add save-compat code.

## Running and seeing the game

Use the `run-game` skill (`.claude/skills/run-game/SKILL.md`): `desktop:run` starts an in-game HTTP debug bridge on `127.0.0.1:7777` for screenshots, UI tree, input injection and pause/step. Use it to verify changes in the real game. Prefer it over computer-use, since it works while the user is at the PC.

## Gotcha: world saves churn git

`android/assets/DungeonPunch/` (worlds, prefs) is partly tracked. The game no longer wipes worlds on startup (unless `Main.DEV_WIPE_WORLDS_ON_START`), but playing via `desktop:run` still writes new `world NNNNN/` folders and prefs there: `git restore` / trash them afterwards unless the user wants them committed. Golden runs use a scratch copy under `build/golden/runs/` and don't touch it.
