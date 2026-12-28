#!/bin/sh
# fetch.sh [<list>]: fetches into lib/ the jars the programs here run, each held to the hash in <list> (jars.sha256; those with
# windows, which tests/windows/run.mjs starts, are in windows.sha256). Nothing of them is committed.
# MAVEN names the repository (default: Google's mirror of Maven Central, which does not turn a burst of requests away).
set -e
cd "$(dirname "$0")"
mkdir -p lib
MAVEN=${MAVEN:-https://maven-central.storage-download.googleapis.com/maven2}
while read -r hash path; do
  file=lib/${path##*/}
  [ -f "$file" ] && echo "$hash  $file" | sha256sum -c --status && continue
  case $path in https:*) from=$path ;; *) from=$MAVEN/$path ;; esac
  curl -sSfL --retry 4 -o "$file.part" "$from"
  echo "$hash  $file.part" | sha256sum -c --status || { echo "fetch.sh: $path does not have its hash" >&2; rm -f "$file.part"; exit 1; }
  mv "$file.part" "$file"
done < "${1:-jars.sha256}"
