#!/bin/bash
# SPDX-License-Identifier: MIT
# All tests of the windows: the protocol and the page in Chromium; with $SHIM, $DESKTOP_JAVA and the kit, the C half too.
set -e
cd "$(dirname "$0")"
node --test wire.test.mjs keys.test.mjs
node --test --test-concurrency=1 --test-timeout=60000 page.test.mjs density.test.mjs touch.test.mjs
if [ -n "${SHIM:-}" ] && [ -n "${DESKTOP_JAVA:-}" ]; then
  node --experimental-wasm-exnref --test --test-concurrency=1 --test-timeout=60000 host.test.mjs
else
  echo "host.test.mjs not run: SHIM and DESKTOP_JAVA are not set" >&2
fi
