"""Capture or check the desktop framebuffer scenes in test-golden/manifest.json."""
import argparse
import json
import math
import os
from pathlib import Path
import shutil
import signal
import socket
import subprocess
import sys
import tempfile
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode
from urllib.request import urlopen


ROOT = Path(__file__).resolve().parents[1]
BASE = ROOT / "test-golden"
BUILD = ROOT / "build" / "golden"
DT = 1 / 60


def request(port, endpoint, **params):
    url = f"http://127.0.0.1:{port}/{endpoint}?" + urlencode(params)
    try:
        with urlopen(url, timeout=60) as response:
            return json.load(response)
    except HTTPError as exc:
        raise RuntimeError(f"/{endpoint}: {exc.read().decode()}") from exc


def perform(port, action, args):
    if action == "step":
        request(port, "step", frames=args, dt=DT)
    elif action == "ready":
        for _ in range(200):
            request(port, "step", frames=30, dt=DT)
            state = request(port, "state")
            if state["loading"] or state["showingLogo"]:
                continue
            if args == "menu" and state["mainMenuShowing"]:
                expected = (BASE / "system-order.txt").read_text().splitlines()
                if state["systems"] != expected:
                    raise RuntimeError(f"unexpected Ashley system order: {state['systems']}")
                return
            if args == "world" and state.get("player") and not state["mainMenuShowing"]:
                return
            if args == "placed" and state.get("placed"):
                return
        raise RuntimeError(f"{args} never became ready: {state}")
    else:
        request(port, action, **args)


def render(run, output):
    width, height = run["window"]
    # Use a private port so a developer's bridge on 7777 can stay open.
    with socket.socket() as sock:
        sock.bind(("127.0.0.1", 0))
        port = sock.getsockname()[1]
    wrapper = ROOT / ("gradlew.bat" if os.name == "nt" else "gradlew")
    cmd = [str(wrapper), "--no-daemon", "desktop:run", "-Pgolden=true",
           f"-Pbridge.port={port}", f"-Pgolden.width={width}", f"-Pgolden.height={height}"]
    log_path = output / f"gradle-{width}x{height}.log"
    print(f"Launching {width}x{height}, log {log_path}", flush=True)
    with log_path.open("wb") as log:
        process = subprocess.Popen(cmd, cwd=ROOT, stdout=log, stderr=subprocess.STDOUT,
                                   stdin=subprocess.DEVNULL, start_new_session=os.name != "nt")
        connected = False
        try:
            deadline = time.monotonic() + 240
            while process.poll() is None and time.monotonic() < deadline:
                try:
                    ping = request(port, "ping")
                    break
                except URLError:
                    time.sleep(0.25)
            else:
                raise RuntimeError(f"bridge did not start, see {log_path}")
            if not ping["paused"] or ping["frame"] != 0:
                raise RuntimeError("expected a fresh golden bridge paused at frame zero")
            connected = True
            if [ping["width"], ping["height"]] != run["window"]:
                raise RuntimeError(f"unexpected framebuffer size: {ping}")
            request(port, "pause")
            request(port, "fixeddt", on=1, dt=DT)
            previous_x = None
            for scene in run["scenes"]:
                name = scene["name"]
                print(f"Rendering {name}", flush=True)
                for action, args in scene["actions"]:
                    perform(port, action, args)
                state = request(port, "state")
                x = state.get("player", {}).get("x")
                if "facing" in scene and state["facing"] != scene["facing"]:
                    raise RuntimeError(f"{name}: player faces {state['facing']}")
                if scene.get("negativeX") and x >= 0:
                    raise RuntimeError(f"{name}: expected negative world x, got {x}")
                if scene.get("grounded") and not state.get("grounded"):
                    raise RuntimeError(f"{name}: player is not standing on the ground")
                if "direction" in scene and (x - previous_x) * scene["direction"] <= 0:
                    raise RuntimeError(f"{name}: unexpected player motion {previous_x} -> {x}")
                if "space" in scene and not state["space"].startswith(scene["space"]):
                    raise RuntimeError(f"{name}: the player is in {state['space']}")
                if "zoom" in scene and not math.isclose(state["zoom"], scene["zoom"], abs_tol=0.0001):
                    raise RuntimeError(f"{name}: rendered zoom is {state['zoom']}")
                previous_x = x
                shot = request(port, "screenshot", path=str(output / (name + ".png")))
                if [shot["w"], shot["h"]] != run["window"]:
                    raise RuntimeError(f"{name}: framebuffer was resized")
        finally:
            try:
                if connected and process.poll() is None:
                    request(port, "quit")
                    process.wait(timeout=20)
            finally:
                if process.poll() is None:
                    if os.name == "nt":
                        subprocess.run(["taskkill", "/PID", str(process.pid), "/T", "/F"], check=True)
                    else:
                        os.killpg(process.pid, signal.SIGKILL)
                    process.wait()
        if process.returncode:
            raise RuntimeError(f"Gradle exited with {process.returncode}, see {log_path}")


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("mode", choices=["capture", "check"])
    parser.add_argument("--dir", type=Path, default=BASE,
                        help="where the baseline images are (check) or are written (capture); default test-golden. "
                             "Use it to produce candidate images without touching test-golden")
    args = parser.parse_args()
    mode, baseline = args.mode, args.dir
    baseline.mkdir(parents=True, exist_ok=True)
    runs = json.loads((BASE / "manifest.json").read_text())["runs"]
    BUILD.mkdir(parents=True, exist_ok=True)
    output = Path(tempfile.mkdtemp(prefix="shots-", dir=BUILD))
    for run in runs:
        render(run, output)
    if mode == "check":
        subprocess.run(["javac", "-d", str(output), str(ROOT / "tools" / "GoldenDiff.java")],
                       check=True)
    passed = True
    for run in runs:
        for scene in run["scenes"]:
            filename = scene["name"] + ".png"
            actual, expected = output / filename, baseline / filename
            if mode == "capture":
                shutil.copyfile(actual, expected)
                print(f"Captured {expected}")
            else:
                diff = BUILD / "diff" / filename
                diff.parent.mkdir(exist_ok=True)
                result = subprocess.run(["java", "-cp", str(output), "GoldenDiff",
                                         str(actual), str(expected), str(diff),
                                         str(scene.get("maxDifferingPixels", 0))])
                passed &= result.returncode == 0
    return 0 if passed else 1


if __name__ == "__main__":
    try:
        sys.exit(main())
    except (OSError, RuntimeError, subprocess.SubprocessError) as error:
        sys.exit(f"FAIL {error}")
