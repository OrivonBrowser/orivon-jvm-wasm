#!/usr/bin/env bash
# make.sh <folder>: the project of starts/, ready for `npm install` of the packages and `npx orivon-sdk build`, and for oracle.mjs, which runs in it.
# DESKTOP_JAVA makes the jars, orivon-cc of the compiler kit (on the PATH) the program there.wasm.
set -euo pipefail
H=$(cd "$(dirname "$0")" && pwd); O=${1:?the folder to make}; : "${DESKTOP_JAVA:?}"; unset JAVA_TOOL_OPTIONS
mkdir -p "$O/lib" "$O/sub"; O=$(cd "$O" && pwd); T=$(mktemp -d); trap 'rm -rf "$T"' EXIT
cp "$H"/{index.html,main.js,cases.js,oracle.mjs,orivon.json,package.json} "$O"/
jar () { local to=$1 main=$2; shift 2; rm -rf "$T/c"; "$DESKTOP_JAVA/bin/javac" --release 17 -cp "$O/lib/util.jar" -d "$T/c" "$@"; printf '%b' "$main" > "$T/m"; "$DESKTOP_JAVA/bin/jar" --create --file "$O/$to" --manifest "$T/m" --date 2026-01-01T00:00:00Z -C "$T/c" .; }
mkdir -p "$T/s/lib"
echo 'package lib; public class Util { public static String hello() { return "hello from util"; } }' > "$T/s/lib/Util.java"
echo 'public class App { public static void main(String[] a) { System.out.println(lib.Util.hello()); } }' > "$T/s/App.java"
jar lib/util.jar '' "$T/s/lib/Util.java"
jar lib/app.jar '' "$T/s/App.java"
jar lib/cp.jar 'Main-Class: App\nClass-Path: util.jar\n' "$T/s/App.java"
jar site.jar 'Main-Class: Main\n' "$H/Main.java"
echo 'public class Single { public static void main(String[] a) { System.out.println("single " + String.join(",", a)); } }' | tee "$O/Single.java" > "$O/sub/Single.java"
echo '-jar site.jar args from file' > "$O/argfile"; echo marker | tee "$O/marker.txt" > "$O/sub/marker.txt"
mkdir -p "$O/public"; orivon-cc -O1 "$H/there.c" -o "$O/public/there.wasm"
