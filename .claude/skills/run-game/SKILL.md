---
name: run-game
description: Launches the Grav Boot libGDX desktop game and drives it through the in-process debug bridge (localhost HTTP) - take screenshots, dump the scene2d UI tree, inject keyboard/mouse input, pause and step frames, read logs. Use when asked to run the game, see it, click/press things in it, or confirm a change works in the real game.
---

# Run and drive Grav Boot

The game (`desktop:run`) starts a debug bridge on `http://127.0.0.1:7777` (override: `./gradlew desktop:run -Pbridge.port=7801`).
All endpoints are `GET` with query params and return JSON (`{"error": ...}` with 4xx/5xx on failure). Output goes to
`F:/_dev/grav_boot/build/bridge/` (`shots/*.png`, `game.log`). Android is not supported.

## Launch

1. Start in the background (do not wait for it to exit): `./gradlew.bat desktop:run` (run_in_background).
2. Poll until up: `curl -s http://127.0.0.1:7777/ping` (first build can take minutes). The game shows a loading logo
   for a few seconds; `/state` has `loading` / `mainMenuShowing`.
3. Stop with `curl -s http://127.0.0.1:7777/quit` (then the gradle task exits). If a stale game is already listening on
   the port, `/quit` it first.

`tools/bridge.sh <endpoint> [k=v ...]` is a thin curl wrapper, e.g. `tools/bridge.sh click x=100 y=200`.

## Coordinates

libGDX screen coordinates: origin TOP-LEFT, y DOWN, window pixels (window is 1200x600; `/ping` returns the size).
`/ui` returns both `stage` bounds (scene2d, y up) and `screen` bounds (y down, what input endpoints use).
Part of the game UI (e.g. inventory slots, world) is not scene2d actors, so it is not in `/ui`; use screenshot + raw x,y.

## Endpoints

| Endpoint | Purpose |
|---|---|
| `/ping` | ok, frame, paused, window size (also proves the render loop is alive) |
| `/state[?reset=1]` | frame, paused, fps, window, engine `tick`, `entities`, `player` {x,y,tileX,tileY} (world units), `stageActors`, `mainMenuShowing`, `loading`, `showingLogo`, held virtual input, pending tasks. `frameMs` / `maxFrameMs` / `hitchFrames` (frames over 25 ms) / `measuredFrames` are the cost of the game's `render()` on the GL thread; `reset=1` restarts the maxima and counts after answering |
| `/screenshot[?path=&ui=1]` | PNG of the framebuffer at the end of the next frame; returns absolute `path`, w, h. Default `build/bridge/shots/shot-<frame>.png`. Then `Read` the PNG. `ui=1` embeds the UI dump |
| `/ui[?all=1]` | Visible scene2d tree: `id` path ("0/3/1"), class, name, text, visible, touchable, listeners, `stage` + `screen` rects, children. `all=1` includes invisible |
| `/click?x=&y=[&button=0&frames=1]` | touch down, hold `frames` frames, touch up |
| `/click?actor=<sel>` | click centre of an actor; `<sel>` = path id (`0/3/1`), actor name, exact text, or prefixed `text=Play` / `name=foo` / `path=0/1`. Shortcuts `text=`, `name=`, `path=` also work. Response lists what was clicked |
| `/down` `/up` `[?x=&y=&button=]`, `/move?x=&y=`, `/scroll?amount=1` | raw pointer events (`/move` becomes a drag while down) |
| `/drag?x1=&y1=&x2=&y2=[&frames=10]` | press, interpolated drag over N frames, release |
| `/key?key=SPACE[&frames=1]` | key down, hold N frames, key up. `key=A,SHIFT_LEFT` presses a chord; `code=62` for raw keycodes |
| `/keydown?key=` `/keyup?key=` `/type?text=` | hold/release a key; send keyTyped chars (URL-encode spaces: `%20`) |
| `/pause` `/resume` | freeze game time (render continues so screenshots work) / run again |
| `/step?frames=N[&dt=0.016667]` | while paused: advance exactly N frames with a fixed dt, then stay paused; returns when done |
| `/wait?frames=N` | running mode: respond after N frames |
| `/fixeddt?on=1&dt=0.016667` | fixed frame delta while running (deterministic); `on=0` to go back to real time |
| `/clear` | release all virtual keys/pointers and drop pending scheduled input |
| `/world` | active space (`DUNGEON(id,level)` / `SURFACE`), loaded chunk count, every `Door` (id, x, y, kind, dungeon, level) and `LevelEntrance` (index, x, y) |
| `/teleport?x=&y=[&surface=1&above=2]` | put the first player at a world position (use a door's x,y from `/world` to walk through it). `surface=1` ignores `y` and stands `above` (default 2) tiles over the natural surface at that x; use `above=6` to hop over doors when simulating running |
| `/path?x=&y=` | click-to-move for the first player to a world tile (the command `InputRouter` sends on a click, without the click also using the held item); the result is in `/log` (`wait for path action` FOUND / `pathfinding system` no path) |
| `/block?x=&y=[&set=v][&back=1]` | read a world tile (or set it, e.g. `set=0` to break it; `back=1` reads/sets the back wall); 409 if no chunk is loaded there |
| `/entities[?list=1]` | engine entities grouped by component set (with counts); `list=1` also lists each id, position and, for sprite animations, `animStarted` / `animGuides` (an item that restored with `animStarted:false` is invisible). For finding strays, e.g. after a restore |
| `/sky?light=0.9` | debug override of the surface sky light intensity (`light=0` turns it off, no value restores the default) |
| `/log?since=N[&max=]` | buffered game log lines `{seq,t,level,text}`; pass back `last` as `since`. Includes stdout/stderr and crashes; also in `build/bridge/game.log` |
| `/quit` | exit the game |

Key names are case-insensitive `Input.Keys` names: `SPACE`, `A`, `LEFT`, `ESCAPE`, `ENTER`, `NUM_1`, `F1`, `SHIFT_LEFT`...
(aliases: `ESC`, `CTRL`, `SHIFT`, `ALT`). Game controls are typically A/D/W/SPACE style keys read by polling, which the bridge supports.

## Workflows

- See the game: `curl -s 'http://127.0.0.1:7777/screenshot'` -> Read the returned `path`.
- Press a menu button: `/ui` (find the text/id) -> `/click?text=Play` -> wait ~30 frames (`/wait?frames=30`) -> `/screenshot`.
- Hold a key for 2 seconds of frames: `/key?key=D&frames=120` (returns when the key is released).
- Creating a world: long-press Start (`/down` on it, `/wait?frames=200`, `/up`), click `New World`, then pick the new
  `world NNNNN` button in that table and click it; the table goes back to Start after the next `New World` click. Worlds
  are created under `android/assets/DungeonPunch/_worlds/` and must be trashed afterwards (see CLAUDE.md).
- Dungeon travel: `/world` lists the doors; `/teleport` onto a `LEVEL_DOWN`/`LEVEL_UP`/`TO_SURFACE` door uses it.
- Deterministic stepping: `/pause`, then input commands (they return `queued:true, stepsNeeded:N` and only fire as frames
  advance), `/step?frames=N`, `/screenshot`, `/state`. All timed input is in frames, so it is exact under pause/step.
  While paused, `/screenshot` and `/ui` still work immediately.
- After a failure or hang check `/log`; if the render thread crashed, `/log` still works and `/ping` returns 503.

## Notes

- The simulation holds (spinner after 150 ms) while a chunk in the 3x3 around the player is not ready, so a `/teleport` into unloaded terrain pauses the game's tick (`/state` `tick` stops) until it is in. `JAVA_TOOL_OPTIONS=-Dworld.jobDelayMs=300` slows every world job by 300 ms to see this. Hop-walking a surface test: `/teleport?x=<x+1>&surface=1&above=6` every ~0.1 s is about running speed (10 tiles/s); frames over 25 ms show in `/state` `hitchFrames`.
- World jobs (chunk generation, load, save) compute on a background thread. Golden runs run them inline, one per
  frame (deterministic); `JAVA_TOOL_OPTIONS=-Dworld.sync=true ./gradlew.bat desktop:run` does the same for a normal run,
  to compare frame times with `/state`.
- The bridge is only active when started via `desktop:run` (`-Dbridge=true`); the normal launcher is unchanged.
- Game code that calls `Gdx.graphics.getDeltaTime()` directly (not via `Main`) keeps real time while paused.
- Real mouse movement over the window overrides the virtual pointer position; avoid touching the window while driving.

## Golden framebuffer tests

From the repository root, run `python tools/golden.py capture` to record the scenes in
`test-golden/manifest.json`, then `python tools/golden.py check` for an independent replay.
Capture replaces the baseline PNGs once every scene has rendered. Review them before committing.
Both commands need Python 3, the project JDK and a desktop OpenGL display.

Each window size starts a fresh game on a private loopback port, with seeded randomness,
virtual input, isolated preferences and saves, and fixed 1/60-second steps. Actions in a
manifest run are cumulative. A failed check prints the changed pixel count, writes a magenta
difference mask to `build/golden/diff/<scene>.png`, and exits nonzero. The optional per-scene
`maxDifferingPixels` defaults to zero. A missing baseline or a size change always fails.

The 12 scenes cover character selection, grounded idle at both sizes (on the surface), two frames of a
rightward walk, both sprite facings, an extra light 16 tiles right and three tiles above
the player at camera zooms 1, 2 and 3, and the first level of the spawn column's dungeon (the golden-only
`/golden/enter-dungeon` route puts the player on the nearest surface entrance; `ready placed` waits for the arrival).
Larger zoom values shrink the world on screen. The odd-size run's last scene places the player just beyond the
world's left edge (`/golden/left-edge`, level with the surface there) and steps 90 frames, to exercise negative
fractional coordinates with the normal camera and sprite renderer.
`python tools/golden.py capture --dir build/golden-candidates` writes candidate images without touching `test-golden/`;
`check --dir DIR` compares against them.
