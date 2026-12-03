#!/usr/bin/env bash
# Usage: tools/bridge.sh <endpoint> [key=value ...]   e.g. tools/bridge.sh click x=100 y=200
# Port via BRIDGE_PORT (default 7777). Values are URL-encoded automatically.
ep="${1:?usage: bridge.sh <endpoint> [k=v ...]}"; shift
args=()
for kv in "$@"; do args+=(--data-urlencode "$kv"); done
curl -s -G --max-time "${BRIDGE_TIMEOUT:-120}" "http://127.0.0.1:${BRIDGE_PORT:-7777}/${ep#/}" "${args[@]}"
echo
