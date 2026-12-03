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
| `/state` | frame, paused, fps, window, engine `tick`, `entities`, `player` {x,y,tileX,tileY} (world units), `stageActors`, `mainMenuShowing`, `loading`, `showingLogo`, held virtual input, pending tasks |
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
| `/log?since=N[&max=]` | buffered game log lines `{seq,t,level,text}`; pass back `last` as `since`. Includes stdout/stderr and crashes; also in `build/bridge/game.log` |
| `/quit` | exit the game |

Key names are case-insensitive `Input.Keys` names: `SPACE`, `A`, `LEFT`, `ESCAPE`, `ENTER`, `NUM_1`, `F1`, `SHIFT_LEFT`...
(aliases: `ESC`, `CTRL`, `SHIFT`, `ALT`). Game controls are typically A/D/W/SPACE style keys read by polling, which the bridge supports.

## Workflows

- See the game: `curl -s 'http://127.0.0.1:7777/screenshot'` -> Read the returned `path`.
- Press a menu button: `/ui` (find the text/id) -> `/click?text=Play` -> wait ~30 frames (`/wait?frames=30`) -> `/screenshot`.
- Hold a key for 2 seconds of frames: `/key?key=D&frames=120` (returns when the key is released).
- Deterministic stepping: `/pause`, then input commands (they return `queued:true, stepsNeeded:N` and only fire as frames
  advance), `/step?frames=N`, `/screenshot`, `/state`. All timed input is in frames, so it is exact under pause/step.
  While paused, `/screenshot` and `/ui` still work immediately.
- After a failure or hang check `/log`; if the render thread crashed, `/log` still works and `/ping` returns 503.

## Notes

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

The 11 scenes cover character selection, grounded idle at both sizes, two frames of a
rightward walk, both sprite facings, and an extra light 16 tiles right and three tiles above
the player at camera zooms 1, 2 and 3. Larger zoom values shrink the world on screen.
The last odd-size scene places the player just beyond the left map edge and steps once
to exercise negative fractional coordinates with the normal camera and sprite renderer.
