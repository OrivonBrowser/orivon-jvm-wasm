#!/bin/bash
# image.sh <modules> <out folder>: the release of dist.sh (INTERFACES.md, J3) of the build that is there, with an image of the modules named (comma
# separated; what they require comes with them; "all" is every module). `jdeps --print-module-deps app.jar` says what a jar needs.
# What lib/modules weighs with --strip-debug, uncompressed, in MB: java.base 27; with java.logging +0.2, jdk.unsupported +0.1,
# jdk.zipfs +0.2, jdk.httpserver +0.3, java.management +1.5, java.naming +1.2, java.net.http +3.3, jdk.compiler +8.6, java.xml +10.5
# (java.sql +10.8, which brings it); all modules 110. Ordering the classes changes nothing: the file is read whole.
# IMAGE_JLINK_FLAGS goes to jlink: --compress=zip-6 leaves a little under half, for a site made without the plugin, which reads no compressed image;
# with --strip-debug the image is a fifth smaller and the JDK's stack traces have no line numbers.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); modules=${1:?usage: image.sh <modules> <out folder>}; out=${2:?usage: image.sh <modules> <out folder>}
[ "$modules" != all ] || modules=ALL-MODULE-PATH
DIST_BUILD=no IMAGE_MODULES=$modules JLINK_FLAGS=${IMAGE_JLINK_FLAGS-} bash "$R/scripts/dist.sh" "$out"
