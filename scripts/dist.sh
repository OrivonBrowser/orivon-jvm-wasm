#!/bin/bash
# dist.sh [<out folder>]: java.wasm, jspawnhelper.wasm and the files Java reads (INTERFACES.md, J3) from clean sources, by one command, into <out folder> (default dist/).
# Run again it goes on from what is there: `make` rebuilds what changed, and only the release is written anew. DIST_BUILD=no writes the release of a build that is finished.
# DIST_JAVAFX=no leaves JavaFX out, in a tree where it was not built.
# DIST_PIC=yes also builds the program that loads libraries (ORIVON_BUILD=pic, another ten minutes) and adds it as java-pic.wasm.
# DEBUG_LEVEL=fastdebug builds a Java for finding faults, never for a site: HotSpot's asserts and verifiers are in it. It has a build folder of its own.
# JV_ROOT and JOBS as in port/build.sh. KIT_ARCHIVE is the archive of the compiler kit (scripts/compiler.sh): it is checked and unpacked into
# $JV_ROOT/orivon-wasix, and that is the kit of this build, whatever KIT or PATH name. Prints how long each part took.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); OUT=${1:-$R/dist}; : "${JV_ROOT:?}"
export ORIVON_BUILD=${ORIVON_BUILD:-eh}
export DEBUG_LEVEL=${DEBUG_LEVEL:-release}
export JV_ROOT BUILDDIR=${BUILDDIR:-$JV_ROOT/build$([ "$ORIVON_BUILD" = eh ] || echo "-$ORIVON_BUILD")$([ "${DEBUG_LEVEL:-release}" = release ] || echo "-$DEBUG_LEVEL")}
# lib/modules stays uncompressed: the plugin takes the modules a site's jars need out of it and reads no compressed ones, and packed as one
# file (below) it is smaller than with --compress=zip-6, 54 MB against 69 with JavaFX, where a site holds no file over 64 MiB.
export JLINK_FLAGS=${JLINK_FLAGS-}
export KIT=$JV_ROOT/orivon-wasix
part () { local name=$1 t=$SECONDS; shift; "$@" || { echo "dist.sh: $name failed" >&2; exit 1; }; echo "dist.sh: $name: $((SECONDS - t)) s"; }
configured () { compgen -G "$BUILDDIR/spec.gmk" > /dev/null || bash "$R/port/build.sh" configure; }
# A tree keeps the compiler it was configured with, whatever KIT says later.
own_compiler () {
  local cc; cc=$(sed -n 's/^CC *:= *//p' "$BUILDDIR/spec.gmk" | tr ' ' '\n' | grep 'orivon-cc$' | head -1)
  [ "$cc" = "$KIT/bin/orivon-cc" ] || { echo "dist.sh: $BUILDDIR was configured with the compiler '$cc', and this build's is $KIT/bin/orivon-cc: remove $BUILDDIR" >&2; return 1; }
}

part "compiler kit" bash "$R/scripts/compiler.sh" "$KIT"
if [ "${DIST_BUILD:-yes}" != no ]; then
  part sources bash "$R/scripts/sources.sh"
  part configure configured
  part "the compiler's own place" own_compiler
  part hotspot bash "$R/port/build.sh" make hotspot-zero-static-libs
  [ "${DIST_JAVAFX:-yes}" = no ] || part JavaFX bash "$R/port/build.sh" javafx
  part "libraries, classes, launcher" bash "$R/port/build.sh" make static-launchers exploded-image jrtfs-jar
fi
image=$BUILDDIR/orivon-dist; rm -rf "$image"
part image bash "$R/port/image.sh" "$image"

home=usr/lib/jvm/orivon
rm -rf "$OUT/jdk"; mkdir -p "$OUT/jdk"
cp -R "$image/$home/." "$OUT/jdk/"
# These two are programs, which a site ships beside the files (J3).
mv "$OUT/jdk/bin/java" "$OUT/java.wasm"; rmdir "$OUT/jdk/bin"; mv "$OUT/jdk/lib/jspawnhelper" "$OUT/jspawnhelper.wasm"
rm -rf "$image"

# What the works in these files ask to be given along with them, in the words OpenJDK keeps for each, OpenJFX's and the
# fonts' where they are in, and the compiler kit's.
kit=$KIT
javafx=no; ! grep -q javafx "$BUILDDIR/support/static-native/launcher/orivon/static_dlfcn.c" 2> /dev/null || javafx=yes
notice () { # notice <whose> <file>...
  local whose=$1 f; shift
  for f in "$@"; do [ -f "$f" ] || { echo "dist.sh: there is no $f, which the notices need" >&2; exit 1; }
    local name=${f#"$JV_ROOT/"}; printf '\n======== %s: %s\n\n' "$whose" "${name#"$kit/"}"; cat "$f"; done
}
{
  echo "java.wasm is GPL-2.0-only as a whole: HotSpot, OpenJDK's virtual machine, is GPL-2.0-only without the Classpath Exception."
  echo "jspawnhelper.wasm and jdk/ are GPL-2.0 with the Classpath Exception. SOURCE.txt says where the source of all of it is."
  echo "The works they are built from, each with its own words, follow."
  notice OpenJDK "$JV_ROOT"/jdksrc/{LICENSE,ASSEMBLY_EXCEPTION,ADDITIONAL_LICENSE_INFO} $(find "$JV_ROOT"/jdksrc/src/*/{share,unix,linux}/legal -type f 2> /dev/null | sort)
  [ $javafx = no ] || notice OpenJFX "$JV_ROOT"/jfxsrc/{LICENSE,ADDITIONAL_LICENSE_INFO,ASSEMBLY_EXCEPTION} $(find "$JV_ROOT"/jfxsrc/modules/*/src/main/legal -type f | sort)
  notice "DejaVu fonts" "$JV_ROOT/fonts/LICENSE"
  notice "compiler kit" $(find "$kit/licenses" -type f | sort)
} > "$OUT/THIRD-PARTY-NOTICES"
python3 -I "$R/scripts/source-txt.py" "$R" "$kit" "$JV_ROOT" $javafx > "$OUT/SOURCE.txt"

python3 -I - "$OUT" "/$home" <<'PY'
import gzip, hashlib, json, os, sys
out, home = sys.argv[1:3]
def sha(url):
    with open(os.path.join(out, url), 'rb') as f: return hashlib.file_digest(f, 'sha256').hexdigest()
MIB = 1 << 20
def shipped(url):
    # A file of a site holds 64 MiB at most: a larger one is shipped packed (J3), and stands unpacked beside it for a run in Node.
    file = {'url': url, 'sha256': sha(url)}
    if os.path.getsize(os.path.join(out, url)) <= 64 * MIB: return file
    with open(os.path.join(out, url), 'rb') as f, open(os.path.join(out, url + '.gz'), 'wb') as to:
        to.write(gzip.compress(f.read(), 9, mtime=0))
        size = to.tell()
    if size > 64 * MIB: sys.exit(f'dist.sh: {url} is {size} bytes packed, and a site holds no file over {64 * MIB}')
    print(f'dist.sh: {url} packed: {os.path.getsize(os.path.join(out, url))} to {size} bytes')
    return {**file, 'url': url + '.gz', 'gzip': True}
release = dict(line.strip().split('=', 1) for line in open(os.path.join(out, 'jdk/release')) if '=' in line)
files = []
for folder, _, names in os.walk(os.path.join(out, 'jdk')):
    for name in names:
        path = os.path.relpath(os.path.join(folder, name), os.path.join(out, 'jdk'))
        files.append({'path': f'{home}/{path}', **shipped(f'jdk/{path}')})
files.append({'path': f'{home}/lib/jspawnhelper', 'url': 'jspawnhelper.wasm', 'sha256': sha('jspawnhelper.wasm')})
listed = {'version': (release.get('JAVA_VERSION') or release['JAVA_RUNTIME_VERSION']).strip('"').split('+')[0], 'home': home, 'program': {'url': 'java.wasm', 'sha256': sha('java.wasm')},
          'files': sorted(files, key=lambda f: f['path'])}
with open(os.path.join(out, 'jdk.json'), 'w') as f: json.dump(listed, f, indent=2); f.write('\n')
PY
# The folders of the machine that built it are in no file of a release: they say whose it was, and make two builds of one source differ.
# An assert of HotSpot does name its file, so a fastdebug build is held to this no more than it is ever shipped.
told=; [ "$DEBUG_LEVEL" != release ] || told=$(grep -rlaF -e "$JV_ROOT/" -e "$kit/" -e "$R/" "$OUT" || true)
[ -z "$told" ] || { echo "dist.sh: these files name a folder of this machine:" $told >&2; exit 1; }
if [ "${DIST_PIC:-no}" = yes ]; then
  [ "$ORIVON_BUILD" = eh ] || { echo "dist.sh: DIST_PIC=yes adds the pic program to an eh release" >&2; exit 1; }
  part "the pic program" env ORIVON_BUILD=pic DIST_PIC=no BUILDDIR= JAVAFX= bash "$R/scripts/dist.sh" "$OUT.pic"
  python3 -I "$R/scripts/add-pic.py" "$OUT" "$OUT.pic"
fi
echo "dist.sh: $OUT, $(du -sh "$OUT" | cut -f1)"
