# Grav Boot

libGDX **1.9.9** game (LWJGL2 desktop backend, Ashley ECS, box2d). Check APIs against 1.9.9 — many newer libGDX methods don't exist here.

- `core/` — all game code (`com.niz`). `desktop/` — launcher + debug bridge. `android/assets/` — assets (also the desktop working dir).
- **Targets: Android and desktop.** Game changes must keep working on Android, so keep `core/` free of desktop-only APIs (AWT, `java.nio.file`, LWJGL, etc.). iOS and html modules are legacy and not built.
- The debug bridge (below) is desktop-only by design; it doesn't need an Android equivalent.
- Compile checks: `./gradlew desktop:classes` and `./gradlew android:assembleDebug`.

## Running and seeing the game

Use the `run-game` skill (`.claude/skills/run-game/SKILL.md`): `desktop:run` starts an in-game HTTP debug bridge on `127.0.0.1:7777` for screenshots, UI tree, input injection and pause/step. Use it to verify changes in the real game. Prefer it over computer-use, since it works while the user is at the PC.

## Gotcha: world saves churn git

On startup the game deletes and regenerates `android/assets/DungeonPunch/_worlds/`, which is tracked. After running the game, `git restore` the deleted world file and trash the new `world NNNNN/` folder, unless the user wants them committed.
