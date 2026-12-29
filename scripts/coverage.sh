#!/bin/bash
# Which lines of the compiler of hot methods, and of what our patches add around it, does no test reach?
#
#   coverage.sh build                      a java.wasm that counts, beside the finished build ($JV_ROOT/build, scripts/dist.sh)
#   coverage.sh run <command>...           the command with that java.wasm as $JAVA_WASM; every Java it starts adds its counts
#   coverage.sh report                     functions, lines and both sides of each branch that nothing reached, from all runs so far
#   coverage.sh clear                      forgets all runs
#   coverage.sh link <java.wasm> "<flags>" <source>...
#                                          the finished build with these sources in place of its own, compiled with these flags beside
#                                          their own (LINK_WITH: more for the linker). scripts/mutate.py uses it
#
# KIT, SHIM, DESKTOP_JAVA, JAVA_HOME_IMAGE as in scripts/dist.sh and tests/run.sh. LLVM: the folder of llvm-profdata and llvm-cov of the
# kit's clang (21); without it they are fetched, from the Rust project's release that has them. COVERAGE_OUT: $JV_ROOT/coverage.
# Counts are not added atomically: with threads one may be low, but never 0 where something ran.
set -euo pipefail
R=$(cd "$(dirname "$0")/.." && pwd); : "${JV_ROOT:?}"
B=${BUILDDIR:-$JV_ROOT/build}; O=${COVERAGE_OUT:-$JV_ROOT/coverage}; objects=$B/hotspot/variant-zero/libjvm/objs/static
kit=$JV_ROOT/orivon-wasix
COUNTED="wasmJit wasmJitHost stack_zero zeroInterpreter_zero vm_version_zero stubGenerator_zero os_linux_zero bytecodeInterpreter method serialHeap jni"

link () { # link <out> <flags> <source>...
  local out=$1 flags=$2 dir s name; shift 2; dir=$(dirname "$out")/objects-$(basename "$out" .wasm); mkdir -p "$dir"
  local own=() jobs=0
  for s in "$@"; do
    name=$(basename "$s" .cpp)
    [ -f "$objects/$name.o.cmdline" ] || { echo "coverage.sh: $name is no part of the build" >&2; return 1; }
    # The build's own command, for another source and another object.
    python3 -I - "$objects/$name.o.cmdline" "$dir/$name.o" "$s" "$flags" > "$dir/$name.sh" <<'PY'
import re, shlex, sys
line, out, source, flags = open(sys.argv[1]).read(), *sys.argv[2:]
words = shlex.split(line)
words[words.index('-o') + 1] = out
words[words.index('-MF') + 1] = out[:-2] + '.d'
at = next(i for i in range(len(words) - 1, 0, -1) if words[i].endswith('.cpp') and not words[i].startswith('-'))
words[at] = source
print(shlex.join(words + shlex.split(flags)))
PY
    if [ ! -f "$dir/$name.o" ] || [ "$s" -nt "$dir/$name.o" ] || ! cmp -s "$dir/$name.sh" "$dir/$name.done"; then
      while [ "$(jobs -rp | wc -l)" -ge "${JOBS:-3}" ]; do wait -n || return 1; done
      { PATH=$kit/bin:$PATH bash "$dir/$name.sh" > "$dir/$name.log" 2>&1 && cp "$dir/$name.sh" "$dir/$name.done" || { grep -m5 -A3 'error:' "$dir/$name.log"; echo "coverage.sh: $s does not compile" >&2; }; } &
    fi
    own+=("$dir/$name.o")
  done
  wait
  for s in "$@"; do name=$(basename "$s" .cpp); cmp -s "$dir/$name.sh" "$dir/$name.done" || return 1; done
  # The launcher's own command, which takes the whole of libjvm.a: another one with these objects in it.
  cp "$objects/libjvm.a" "$dir/libjvm.a"; PATH=$kit/bin:$PATH orivon-ar -r -cs "$dir/libjvm.a" "${own[@]}"
  python3 -I - "$B/support/static-native/launcher/BUILD_LAUNCHER_java_run_ld.cmdline" "$out" "${LINK_WITH:-}" "$dir/libjvm.a" > "$dir/link.sh" <<'PY'
import shlex, sys
words = shlex.split(open(sys.argv[1]).read())
words[words.index('-o') + 1] = sys.argv[2]
print(shlex.join([sys.argv[4] if w.endswith('/libjvm.a') else w for w in words] + shlex.split(sys.argv[3])))
PY
  (cd "$B" && PATH=$kit/bin:$PATH ORIVON_BUILD=${ORIVON_BUILD:-eh} bash "$dir/link.sh") > "$dir/link.log" 2>&1 || { grep -m8 -i error "$dir/link.log" | cut -c1-400; echo "coverage.sh: the link failed ($dir/link.log)" >&2; return 1; }
  # As port/image.sh does with the program it ships.
  [ ! -f "${SHIM:-}/scripts/wasix-runnable.mjs" ] || node "$SHIM/scripts/wasix-runnable.mjs" "$out"
}

llvm () {
  [ -n "${LLVM:-}" ] && { echo "$LLVM"; return; }
  local d=$O/llvm; [ -x "$d/llvm-cov" ] || {
    mkdir -p "$d/new"
    curl -sSfL --retry 4 https://static.rust-lang.org/dist/llvm-tools-1.93.0-x86_64-unknown-linux-gnu.tar.xz | tar xJ -C "$d/new" --strip-components=6
    mv "$d"/new/* "$d"/
    # The programs look for their library in ../lib.
    ln -sfn llvm "$O/lib"
  }
  echo "$d"
}

case ${1:-} in
  build)
    mkdir -p "$O/tools"; sources=()
    for s in $COUNTED; do sources+=("$(tr ' ' '\n' < "$objects/$s.o.cmdline" | grep "/$s\.cpp$" | tail -1)"); done
    PATH=$kit/bin:$PATH orivon-cc -O1 -pthread -c "$R/scripts/coverage.c" -o "$O/coverage.o"
    LINK_WITH="$O/coverage.o -lclang_rt.profile-wasm32 -Wl,--wrap=_exit -Wl,--wrap=_Exit -Wl,--wrap=abort" link "$O/java.wasm" "-fprofile-instr-generate -fcoverage-mapping" "${sources[@]}"
    ls -l "$O/java.wasm" ;;
  link) shift; link "$@" ;;
  run)
    shift; mkdir -p "$O/raw" "$O/tools"; real=$(command -v node)
    # Whoever starts Java starts Node for it: this one keeps the counts, which lie in the program's /tmp, before its folder goes.
    cat > "$O/tools/node" <<EOF
#!/bin/bash
root=; for ((i = 1; i < \$#; i++)); do [ "\${!i}" = --dir ] && { i=\$((i + 1)); root=\${!i}; break; }; done
[ -n "\$root" ] || exec "$real" "\$@"
"$real" "\$@" <&0 & p=\$!; trap 'kill -TERM \$p' TERM INT; wait \$p; status=\$?; while kill -0 \$p 2> /dev/null; do wait \$p; status=\$?; done
for f in "\$root"/tmp/*.profraw; do [ -e "\$f" ] && mv "\$f" "$O/raw/\$\$-\$(basename "\$f")"; done
exit \$status
EOF
    chmod +x "$O/tools/node"
    export JAVA_WASM=$O/java.wasm JSPAWNHELPER=${JSPAWNHELPER:-$(dirname "${JAVA_HOME_IMAGE:?}")/jspawnhelper.wasm}
    PATH=$O/tools:$PATH "$@" ;;
  llvm) llvm ;;
  clear) rm -rf "$O/raw" "$O/all.profdata" ;;
  report)
    L=$(llvm); cd "$O"; shopt -s nullglob; raw=(raw/*.profraw)
    if [ ${#raw[@]} -gt 0 ]; then
      printf '%s\n' "${raw[@]}" > raw.list; [ -f all.profdata ] && echo all.profdata >> raw.list
      "$L/llvm-profdata" merge --failure-mode=all -f raw.list -o new.profdata; mv new.profdata all.profdata; rm -f "${raw[@]}"
    fi
    "$L/llvm-cov" export java.wasm -instr-profile=all.profdata --skip-expansions > export.json
    python3 -I "$R/scripts/coverage.py" export.json "$R/patches/openjdk" "$O" "${@:2}" ;;
  *) sed -n '2,17p' "$0"; exit 2 ;;
esac
