#!/usr/bin/env bash
# run.sh <script>.mjs [arguments]: one of this folder's scripts in the browser (ORIVON, its built checkout). SITES: build.sh's folder. OUT: where the lines of the cases go.
# ONLY: a pattern of the names of cases. TAB_SANDBOX=1: Chromium's sandbox on, as a visitor has it. Orivon refuses to be run by root, so root runs it as the user ORV_USER (orv).
set -euo pipefail
H=$(cd "$(dirname "$0")" && pwd); S=$1; shift
: "${ORIVON:?}" "${SITES:?}"; OUT=${OUT:-/tmp/life/$(basename "$S" .mjs).jsonl}; mkdir -p "$(dirname "$OUT")"; [ "$(id -u)" = 0 ] && chmod 777 "$(dirname "$OUT")"
user=${ORV_USER:-orv}; if [ "$(id -u)" = 0 ]; then home=$(getent passwd "$user" | cut -d: -f6); else home=$HOME; fi
line=(env -i HOME="$home" LANG=C.UTF-8 PATH="$PATH" CI=true ORIVON="$ORIVON" SITES="$SITES" OUT="$OUT" DESKTOP_JAVA="$DESKTOP_JAVA" ${ONLY:+ONLY="$ONLY"} ${MINUTES:+MINUTES="$MINUTES"} ${SMALL:+SMALL="$SMALL"} ${TAB_SANDBOX:+TAB_SANDBOX="$TAB_SANDBOX"} node "$ORIVON/scripts/run/run-headless.mjs" node --experimental-transform-types --no-warnings --import "$H/orivon-hooks.mjs" "$H/$S" "$@")
cd "$ORIVON"
if [ "$(id -u)" = 0 ]; then exec ${NICE:+nice -n $NICE} runuser -u "$user" -- "${line[@]}"; else exec "${line[@]}"; fi
