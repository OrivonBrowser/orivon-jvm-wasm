#!/usr/bin/env bash
# fences.sh: whether compiled code orders memory at the end of a constructor that was copied into its caller, as a processor other than x86 needs it
# (another thread sees an object's final fields with their values). Reads the code that is made, so it needs no such processor. What java.sh asks for; exit 1 if not.
set -u
here=$(cd "$(dirname "$0")" && pwd); : "${JAVA_ROOT:?}" "${DESKTOP_JAVA:?}"; d=$(mktemp -d "$JAVA_ROOT/tmp/fences.XXXXXX"); trap 'rm -rf "$d"' EXIT
cat > "$d/Fences.java" <<'J'
class Fences {
  static class Plain { int a; }
  static final class One { final int a; One(int v) { a = v; } }
  static class Base { final int b; Base(int v) { b = v; } }
  static final class Two extends Base { final One o; Two(int v) { super(v); o = null; } }
  static Object shared;
  static void plain(int v) { shared = new Plain(); }
  static void one(int v) { shared = new One(v); }
  static void two(int v) { shared = new Two(v); }
  static int none(int v) { return v + 1; }
  public static void main(String[] a) { int s = 0; for (int i = 0; i < 3000; i++) { plain(i); one(i); two(i); s = none(s); } System.out.println(s); }
}
J
"$DESKTOP_JAVA/bin/javac" -d "$d" "$d/Fences.java" || exit 1
wrong=0
for weak in + -; do
  NODE_FLAGS="--require=$here/fences.cjs" "$here/../java.sh" -XX:+PrintWasmJIT "-XX:${weak}WasmWeakMemory" -cp "$d" Fences > "$d/out" 2> "$d/err"
  grep -q '^3000$' "$d/out" || { echo "Fences did not run"; head -5 "$d/err"; exit 1; }
  # new: one after the object is made, and one at the end of each constructor.
  while read -r name want; do
    [ $weak = + ] || want=0
    got=$(sed -n "s/^fences \([0-9]*\) in [a-z]* Fences\.$name(.* g$/\1/p" "$d/err" | sort -u | tr '\n' ' ')
    [ "$got" = "$want " ] || { echo "WasmWeakMemory$weak: $name has '$got' fences, not $want"; wrong=1; }
  done <<< $'none 0\nplain 2\none 2\ntwo 3'
done
[ $wrong = 0 ] && echo "ok: each copied constructor ends with a fence, and x86 has none"; exit $wrong
