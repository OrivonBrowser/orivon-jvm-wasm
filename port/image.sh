#!/usr/bin/env bash
# image.sh <folder>: the files Java runs from (INTERFACES.md, J3), under <folder>/usr/lib/jvm/orivon, from what
# `build.sh make static-launchers exploded-image jrtfs-jar` made: bin/java, lib/modules, conf/, lib/*.
# <folder> can be the `--dir` of wasix-run. A second run replaces what changed.
#
# jlink links only a java.base of its own release string and processor. Any JDK of the same source release
# (BOOTJDK) does, with those two taken from the java.base it is to link: no native build is needed.
#
#   JV_ROOT, BUILDDIR, BOOTJDK   as in build.sh
#   SHIM                         a checkout of orivon-shim: the program then starts 0.3 s sooner on its host
#   JLINK_FLAGS                  more options for jlink, such as --compress=zip-6
#   IMAGE_MODULES                what jlink links, comma separated, with what they require (default: all)
set -euo pipefail
OUT=${1:?usage: image.sh <folder>}
: "${BUILDDIR:=${JV_ROOT:?}/build}" "${BOOTJDK:=$JV_ROOT/bootjdk}" "${JOBS:=$(getconf _NPROCESSORS_ONLN)}"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS JDK_JAVA_OPTIONS CLASSPATH
HOME_DIR=$OUT/usr/lib/jvm/orivon
MODULES=$BUILDDIR/jdk/modules
WORK=$BUILDDIR/orivon-image
LAUNCHER=$BUILDDIR/support/static-native/launcher/java
[[ -f "$LAUNCHER" ]] || { echo "image.sh: no $LAUNCHER: run build.sh make static-launchers exploded-image jrtfs-jar" >&2; exit 1; }

version=$(sed -n 's/^JAVA_RUNTIME_VERSION="\(.*\)"$/\1/p' "$BUILDDIR/jdk/release")
rm -rf "${HOME_DIR:?}/lib"
rm -rf "${WORK:?}/jmods" "${WORK:?}/image"
mkdir -p "$WORK/jmods" "$WORK/base/jdk/internal/misc/resources" "$WORK/base/jdk/internal/util"
cp "$MODULES/java.base/jdk/internal/misc/resources/release.txt" "$WORK/base/jdk/internal/misc/resources/"
cp "$MODULES/java.base/jdk/internal/util/Architecture.class" "$WORK/base/jdk/internal/util/"
java=("$BOOTJDK/bin/java" --patch-module "java.base=$WORK/base")
# The notes make leaves beside the classes (_the.*, _element_lists.*) are no part of Java: some megabytes, with the build's own paths in them.
jmod=("${java[@]}" -m jdk.jlink/jdk.tools.jmod.Main create --target-platform linux-wasm32 --module-version "${version%%[+-]*}" --exclude '**_{the.*,element_lists.marker*}')
# A module with a program of its own says so (`java -m jdk.httpserver`), as OpenJDK's make/modules/<module>/Jmod.gmk has it.
for module in "$MODULES"/*/; do
  name=$(basename "$module"); case $name in java.base | jdk.incubator.*) continue ;; esac
  main=$(sed -n 's/^JMOD_FLAGS_main_class *:= *--main-class *//p' "${JV_ROOT:?}/jdksrc/make/modules/$name/Jmod.gmk" 2> /dev/null || true)
  "${jmod[@]}" ${main:+--main-class "$main"} --class-path "$MODULES/$name" "$WORK/jmods/$name.jmod" &
  while [ "$(jobs -rp | wc -l)" -ge "$JOBS" ]; do wait -n; done
done
while [ "$(jobs -rp | wc -l)" -gt 0 ]; do wait -n; done
# An incubating module is there only for who asks for it (--add-modules), and says so: without these marks it is
# among the modules every program gets, which OpenJDK's own build sees to in make/CreateJmods.gmk.
for module in "$MODULES"/jdk.incubator.*/; do
  [ -d "$module" ] || continue; name=$(basename "$module")
  "${jmod[@]}" --do-not-resolve-by-default --warn-if-resolved=incubating --class-path "$MODULES/$name" "$WORK/jmods/$name.jmod"
done
# java.base last, with the hashes of the others, as OpenJDK builds it (make/CreateJmods.gmk): without them every
# stack trace names a version beside each module, which no desktop Java prints. java.compiler alone may be replaced.
"${jmod[@]}" --class-path "$MODULES/java.base" --module-path "$WORK/jmods" --hash-modules '^(?!java\.compiler$)' "$WORK/jmods/java.base.jmod"
# JavaFX is no part of the JDK, so java.base holds no hash of it.
JAVAFX=${JAVAFX:-${JV_ROOT:+$JV_ROOT/javafx$([[ ${ORIVON_BUILD:-eh} == eh ]] || echo "-$ORIVON_BUILD")}}
if grep -q javafx "$BUILDDIR/support/static-native/launcher/orivon/static_dlfcn.c" 2> /dev/null; then cp "$JAVAFX"/jmods/*.jmod "$WORK/jmods/"; fi
# shellcheck disable=SC2086
"${java[@]}" -m jdk.jlink/jdk.tools.jlink.internal.Main --module-path "$WORK/jmods" --add-modules "${IMAGE_MODULES:-ALL-MODULE-PATH}" \
  ${JLINK_FLAGS:-} --output "$WORK/image"

mkdir -p "$HOME_DIR/bin" "$HOME_DIR/lib" "$OUT/tmp"
cp "$LAUNCHER" "$HOME_DIR/bin/java"
if [[ ${ORIVON_BUILD:-eh} == pic ]]; then
  [[ -z "${KIT:-}" ]] || PATH="$KIT/bin:$PATH"
  sysroot=$(cd "$(dirname "$(command -v orivon-cc)")/../sysroots/sysroot-exnref-ehpic/lib/wasm32-wasi" && pwd)
  python3 "$(dirname "${BASH_SOURCE[0]}")/trim_exports.py" "$HOME_DIR/bin/java" "$sysroot"/lib{c,m,pthread,dl,rt,resolv,util,crypt}.a "$sysroot"/libwasi-emulated-*.a
fi
# The host's rewriting of the program, done once instead of at each start.
if [[ -f "${SHIM:-}/scripts/wasix-runnable.mjs" ]]; then node "$SHIM/scripts/wasix-runnable.mjs" "$HOME_DIR/bin/java"; fi
cp "$WORK/image/lib/modules" "$HOME_DIR/lib/modules"
# -L: make leaves links into its own tree there, which lead nowhere once copied.
cp -RL "$BUILDDIR/jdk/conf" "$HOME_DIR/"
cp "$WORK/image/release" "$HOME_DIR/release"
# The build of the class files alone leaves this line out, and dist.sh and programs that look at a JDK read it.
grep -q '^JAVA_VERSION=' "$HOME_DIR/release" || echo "JAVA_VERSION=\"${version%%[+-]*}\"" >> "$HOME_DIR/release"
# The shared libraries are made from no code, and the program holds the VM: neither is looked for.
# Most entries are links into the build tree: what is copied is the file.
for file in "$BUILDDIR"/jdk/lib/*; do
  case ${file##*/} in
    *.so|zero|server|client|jexec) continue ;;
    # Each is read only by its own module.
    ct.sym) grep -q '^MODULES=.*jdk\.compiler' "$WORK/image/release" || continue ;;
    jfr) grep -q 'jdk\.jfr' "$WORK/image/release" || continue ;;
  esac
  cp -RL --remove-destination "$file" "$HOME_DIR/lib/"
done
# Compilers that read another JDK's classes (Eclipse's) take a folder for a JDK by this file.
if [[ -f "$BUILDDIR/support/modules_libs/java.base/jrt-fs.jar" ]]; then cp "$BUILDDIR/support/modules_libs/java.base/jrt-fs.jar" "$HOME_DIR/lib/"
else echo "image.sh: no jrt-fs.jar: run build.sh make jrtfs-jar" >&2; exit 1; fi
echo "image.sh: $HOME_DIR"
