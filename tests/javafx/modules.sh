#!/usr/bin/env bash
# What javac needs to know JavaFX by: the modules port/build.sh javafx made, taken out of their jmods.
set -e
to=${TMPDIR:-/tmp}/java-javafx-modules; from=${JAVAFX:-${JV_ROOT:?}/javafx}/jmods
if [ ! -e "$to/made" ] || [ -n "$(find "$from" -newer "$to/made" -name '*.jmod')" ]; then
  rm -rf "$to"; mkdir -p "$to"
  for f in "$from"/*.jmod; do "$DESKTOP_JAVA/bin/jmod" extract --dir "$to/$(basename "$f" .jmod)" "$f"; mv "$to/$(basename "$f" .jmod)/classes" "$to/$(basename "$f" .jmod).m"; done
  touch "$to/made"
fi
paths=$(printf '%s:' "$to"/*.m); echo "--module-path"; echo "${paths%:}"; echo "--add-modules"; echo "javafx.controls,javafx.fxml,javafx.swing"
