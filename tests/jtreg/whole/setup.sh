#!/usr/bin/env bash
# setup.sh: readies OpenJDK's own tests for jtreg, for ../all.sh. Run as root (it mounts), after sourcing nothing: it needs DESKTOP_JAVA,
# JAVA_WASM, JAVA_HOME_IMAGE, SHIM, node on the PATH, and JTREG_ROOT, a folder on the disk that takes about 3 GB.
#
# Our program sees one folder as `/`, and jtreg writes absolute paths into everything it hands a test. So that a path is the same for
# both, $JTREG_ROOT/jt is mounted at /jt on this machine and $JTREG_ROOT is the `/` of the program:
#   /jt/jdk    the JDK under test: here one whose bin/java is whole/java.sh, there the one with our program
#   /jt/cjdk   desktop Java: compiles; there a second name of ours, whose javac is a script
#   /jt/test   the tests, /jt/jtreg the harness, /jt/work what a run writes
# Mounting over /jt/jdk must not show inside $JTREG_ROOT, hence the private mount.
set -euo pipefail
here=$(cd "$(dirname "$0")" && pwd); repo=$(cd "$here/../../.." && pwd)
: "${JTREG_ROOT:?}" "${DESKTOP_JAVA:?}" "${JAVA_WASM:?}" "${JAVA_HOME_IMAGE:?}" "${SHIM:?}"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS
for d in /jt/jdk /jt/cjdk /jt; do while mountpoint -q $d; do umount $d; done; done
R=$JTREG_ROOT; mkdir -p "$R"/{jt/work,tmp,home,dl} /jt
TAG=jtreg-8.2.1+1 COMMIT=5afa26a21f06e3f231982f0d0abc50c33d68167c
pin () { python3 -I -c 'import json,sys;print(json.load(open(sys.argv[1]))["sources"]["jdksrc"][sys.argv[2]])' "$repo/deps.json" "$1"; }
if [ ! -e "$R/dl/jdk-done" ]; then
  if [ -d "${JV_ROOT:-/none}/jdksrc/test/jdk" ]; then mkdir -p "$R/jt/repo"; cp -r "$JV_ROOT/jdksrc/"{test,make/conf} "$R/jt/repo/"
  else
    curl -sSfL --retry 5 --retry-all-errors "$(pin url)" -o "$R/dl/jdk.tgz"; echo "$(pin sha256)  $R/dl/jdk.tgz" | sha256sum -c --quiet
    mkdir -p "$R/jt/repo"; tar xzf "$R/dl/jdk.tgz" -C "$R/jt/repo" --strip-components=1; rm "$R/dl/jdk.tgz"
    # Some tests read sources of the class library: src/ stays, the rest of the tree does not.
    ( cd "$R/jt/repo" && rm -rf doc make/data )
  fi
  touch "$R/dl/jdk-done"
fi
if [ ! -e "$R/jt/jtreg/lib/jtreg.jar" ]; then
  # The release for this JDK (make/conf/github-actions.conf), from its sources: nobody publishes the built one with a hash. Its own build
  # checks each part's hash. It needs a JDK older than 26, which still has java.applet.
  old=${JTREG_BUILD_JDK:-}; [ -n "$old" ] || for d in "${JAVA_HOME_21_X64:-/none}" /usr/lib/jvm/java-21-openjdk-amd64; do [ -x "$d/bin/javac" ] && { old=$d; break; }; done
  [ -n "$old" ] || { echo "JTREG_BUILD_JDK: a JDK 17 to 25" >&2; exit 2; }
  [ -d "$R/dl/jtreg" ] || git -c advice.detachedHead=false clone -q --depth 1 -b "$TAG" https://github.com/openjdk/jtreg "$R/dl/jtreg"
  [ "$(git -C "$R/dl/jtreg" rev-parse HEAD)" = $COMMIT ] || { echo "$TAG is not $COMMIT" >&2; exit 2; }
  # Ant builds it. Where this machine has one, that one does: jtreg's own build downloads it from archive.apache.org, which not every network reaches.
  ant=${ANT:-$(command -v ant || true)}; [ -z "$ant" ] || export ANT=$ant
  for maven in https://repo1.maven.org/maven2 https://maven-central.storage-download.googleapis.com/maven2; do
    find "$R/dl/jtreg" -size 0 \( -name '*.jar' -o -name '*.zip' \) -delete
    ( cd "$R/dl/jtreg" && JAVA_HOME=$old JTREG_VERSION=8.2.1 JTREG_BUILD_NUMBER=1 JTREG_VERSION_STRING=8.2.1+1 MAVEN_REPO_URL_BASE=$maven \
      CODE_TOOLS_URL_BASE=https://github.com/openjdk bash make/build.sh --skip-download --jdk "$old" ) > "$R/dl/jtreg.log" 2>&1 && break
  done
  cp -r "$R/dl/jtreg/build/images/jtreg" "$R/jt/jtreg"
fi
# What a test @requires is asked of our Java, which has neither of HotSpot's compilers. The tests written to break those say so there, and
# are the very ones to run on ours: with ORIVON_PRETEND=1 (all.sh, suites of compiler/) both compilers, a server VM in mixed mode and a debug build are said to be there.
# jtreg asks in its own environment, not in that of -e:, so the variable goes to jtreg.
python3 -I - "$R/jt/repo/test/jtreg-ext/requires/VMProps.java" <<'P'
import re, sys
p = sys.argv[1]; s = open(p).read()
for name, said in (('vm.compiler1.enabled', 'true'), ('vm.compiler2.enabled', 'true'), ('vm.debug', 'true'), ('vm.flavor', 'server'), ('vm.compMode', 'Xmixed')):
    if '"%s", () -> "1".equals' % name in s:
        continue
    s, n = re.subn(r'map\.put\("%s", this::(\w+)\)' % re.escape(name), r'map.put("%s", () -> "1".equals(System.getenv("ORIVON_PRETEND")) ? "%s" : \1())' % (name, said), s)
    assert n == 1, name
# A flag of C2's that ours does not have would be `null`, and jtreg takes that for an error of the test.
s = s.replace('() -> String.valueOf(WB.getBooleanVMFlag(flagName))', '() -> { Boolean b = WB.getBooleanVMFlag(flagName); return b == null && "1".equals(System.getenv("ORIVON_PRETEND")) ? "true" : String.valueOf(b); }')
open(p, 'w').write(s)
P
# Inside: our JDK, laid out as a site ships it, with the tools of a JDK as scripts that start the class library's own.
link () { cp -al "$1" "$2" 2> /dev/null || cp -r "$1" "$2"; }
for d in jdk cjdk; do
  h=$R/jt/$d; rm -rf "$h"; mkdir -p "$h"; link "$JAVA_HOME_IMAGE/." "$h/"; mkdir -p "$h/bin" "$h/lib"; rm -f "$h/bin/java"; link "$JAVA_WASM" "$h/bin/java"
  s=$(dirname "$JAVA_WASM")/jspawnhelper.wasm; [ -f "$s" ] && { rm -f "$h/lib/jspawnhelper"; cp "$s" "$h/lib/jspawnhelper"; }
  # VMProps wants to know who made it; a file of its own, since the image's is linked.
  grep -q ^IMPLEMENTOR "$h/release" 2> /dev/null || { cat "$h/release" 2> /dev/null; echo 'IMPLEMENTOR="Orivon"'; } > "$h/release.new"; [ ! -e "$h/release.new" ] || mv "$h/release.new" "$h/release"
  while read -r tool main; do [ -e "$h/bin/$tool" ] || printf '#!/bin/sh\nj=; n=$#; while [ $n -gt 0 ]; do a=$1; shift; case "$a" in -J*) j="$j ${a#-J}" ;; *) set -- "$@" "$a" ;; esac; n=$((n - 1)); done\nexec /jt/%s/bin/java $j -m %s "$@"\n' $d "$main" > "$h/bin/$tool"; chmod 755 "$h/bin/$tool"; done <<'T'
javac jdk.compiler/com.sun.tools.javac.Main
javap jdk.jdeps/com.sun.tools.javap.Main
jar jdk.jartool/sun.tools.jar.Main
javadoc jdk.javadoc/jdk.javadoc.internal.tool.Main
jdeps jdk.jdeps/com.sun.tools.jdeps.Main
jlink jdk.jlink/jdk.tools.jlink.internal.Main
jmod jdk.jlink/jdk.tools.jmod.Main
keytool java.base/sun.security.tools.keytool.Main
jarsigner jdk.jartool/sun.security.tools.jarsigner.Main
serialver jdk.compiler/sun.tools.serialver.SerialVer
T
done
# Outside: the same but for bin/java.
o=$R/outer; rm -rf "$o"; mkdir -p "$o"; link "$R/jt/jdk/." "$o/"; rm -f "$o/bin/java"; cp "$here/java.sh" "$o/bin/java"; chmod 755 "$o/bin/java"
{ printf 'JTREG_ROOT=%q\nSHIM=%q\nNODE=%q\nLAUNCH=%q\n' "$R" "$SHIM" "$(command -v node)" "$repo/tests/launch.sh"; printf 'export JAVA_WASM=%q JAVA_HOME_IMAGE=%q ORIVON=%q TAB_SANDBOX=%q\n' "$JAVA_WASM" "$JAVA_HOME_IMAGE" "${ORIVON:-}" "${TAB_SANDBOX:-1}"; } > "$R/jt/conf"
mount --bind "$R/jt" /jt; mount --make-private /jt; mount --bind "$o" /jt/jdk; mount --bind "$DESKTOP_JAVA" /jt/cjdk
echo "ready: $(/jt/cjdk/bin/java -jar /jt/jtreg/lib/jtreg.jar -version 2>&1 | head -1), ours $(/jt/jdk/bin/java -version 2>&1 | sed -n 2p)"
