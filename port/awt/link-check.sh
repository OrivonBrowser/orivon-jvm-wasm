#!/bin/bash
# link-check.sh: links every static library of java.base and java.desktop, and JavaFX's if it is built,
# whole, with the name table of port/gen_dlfcn.py and nothing in HotSpot's place. Prints what is missing;
# fails if anything but HotSpot's own names is. Then links once more with what is missing left open and
# asks the table for each library's JNI_OnLoad on the host.
#
#   JV_ROOT  the build (java.base-static-libs and java.desktop-static-libs made); SHIM  the host
#   KIT      the compiler kit
set -euo pipefail
: "${JV_ROOT:?}" "${SHIM:?}" "${KIT:?}"
export PATH="$KIT/bin:$PATH" ORIVON_BUILD=eh
port=$(cd "$(dirname "$0")/.." && pwd)
natives="$JV_ROOT/build/support/native"
out=$(mktemp -d /tmp/link-check.XXXXXX)
trap 'rm -rf "$out"' EXIT
libs=()
# libjsig stands before libjvm's signal handling and is not linked into a static launcher.
for a in "$natives"/java.{base,desktop}/*/static/*.a; do [[ $a == */libjsig.a ]] || libs+=("$a"); done
[[ ! -f "$JV_ROOT/javafx/libjavafx.a" ]] || libs+=("$JV_ROOT/javafx/libjavafx.a")
shims=()
for c in "$port"/shim/*.c; do
  [[ -e $c ]] || continue
  o="$out/$(basename "${c%.c}").o"; orivon-cc -pthread -O2 -c "$c" -o "$o"; shims+=("$o")
done
python3 "$port/gen_dlfcn.py" "$out/dlfcn.c" "${libs[@]}" "${shims[@]}"
orivon-cc -pthread -O2 -c "$out/dlfcn.c" -o "$out/dlfcn.o"
names=$(for a in "${libs[@]}"; do orivon-nm --defined-only "$a" 2>/dev/null | awk '$3 ~ /^JNI_OnLoad_/ && $3 !~ /^JNI_OnLoad_dynamic_/ {print $3}'; done | sort -u)
{
  printf '#include <dlfcn.h>\n#include <stdio.h>\n\nstatic const char *names[] = {\n'
  printf '"%s",\n' $names
  cat <<'C'
};

int main(void) {
    int missing = 0, n = sizeof names / sizeof *names;
    for (int i = 0; i < n; i++) {
        if (!dlsym(dlopen(NULL, RTLD_NOW), names[i])) { printf("not in the table: %s\n", names[i]); missing++; }
    }
    printf("%d of %d libraries are found by name\n", n - missing, n);
    return missing;
}
C
} > "$out/main.c"
# The C++ runtime (libharfbuzz, the effects) and libffi are the kit's.
orivon-cc -pthread -O2 -c "$out/main.c" -o "$out/main.o"
link=(orivon-c++ -pthread -O2 "$out/main.o" "$out/dlfcn.o" "${shims[@]}" -Wl,--whole-archive "${libs[@]}" -Wl,--no-whole-archive -lffi -lm
  -Wl,-z,stack-size=8388608 -Wl,--max-memory=4294967296)
"${link[@]}" -Wl,--error-limit=0 -o "$out/strict.wasm" > "$out/link.log" 2>&1 || true
grep -o 'undefined symbol: .*' "$out/link.log" | sed 's/undefined symbol: //' | sort -u > "$out/missing.txt" || true
# What HotSpot exports: jvm.h's JVM_ and jio_ functions, and the two calls libjava makes into it directly.
grep -v '^\(JVM_\|jio_\)' "$out/missing.txt" > "$out/other.txt" || true
echo "missing: $(wc -l < "$out/missing.txt"), of them not HotSpot's JVM_ and jio_: $(wc -l < "$out/other.txt")"
tr '\n' ' ' < "$out/missing.txt"; echo
grep -v 'undefined symbol\|^Error\|^wasm-ld: error: too many' "$out/link.log" | grep -i 'error\|warning' | head -20 || true
"${link[@]}" -Wl,--unresolved-symbols=ignore-all -o "$out/open.wasm"
node --experimental-wasm-exnref "$SHIM/scripts/wasix-run.mjs" "$out/open.wasm"
echo "program with all of them: $(stat -c %s "$out/open.wasm") bytes"
[[ ! -s "$out/other.txt" ]]
