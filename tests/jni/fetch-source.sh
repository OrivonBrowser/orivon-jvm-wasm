# Sourced by the build.sh of a library: get <name> <url> <sha256> unpacks a pinned source into $src/<name>, once.
src=${JNI_SOURCES:-$HOME/.cache/orivon-jvm-jni}
mkdir -p "$src"
get () {
  [ -e "$src/$1/.fetched" ] && return 0
  local f=$src/$1.archive
  curl -sSfL --retry 4 -m 600 "$2" -o "$f"
  echo "$3  $f" | sha256sum -c --quiet || { echo "$1 is not the pinned file" >&2; return 1; }
  rm -rf "${src:?}/$1"; mkdir -p "$src/$1"; tar xf "$f" -C "$src/$1" --strip-components=1; rm -f "$f"; touch "$src/$1/.fetched"
}
