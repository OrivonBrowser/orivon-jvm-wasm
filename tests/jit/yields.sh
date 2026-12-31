#!/usr/bin/env bash
# yields.sh: an exception that is thrown and caught asks nothing of the host. A thread asks it when it disarms a poll that was armed (HostWait), and each frame
# that an exception leaves goes through the same function: a question takes as long as all the rest of an exception. What java.sh asks for; exit 1 if it does.
set -u
here=$(cd "$(dirname "$0")" && pwd); : "${JAVA_ROOT:?}" "${DESKTOP_JAVA:?}"; d=$(mktemp -d "$JAVA_ROOT/tmp/yields.XXXXXX"); trap 'rm -rf "$d"' EXIT
cat > "$d/Yields.java" <<'J'
class Yields {
  static final IllegalStateException MADE = new IllegalStateException();
  static void raise(int i, int deep) { if (deep > 0) raise(i, deep - 1); else if (i >= 0) throw MADE; }
  public static void main(String[] a) {
    int s = 0;
    for (int i = 0; i < 300_000; i++) try { raise(i, i & 3); } catch (IllegalStateException e) { s++; }
    System.out.println(s);
  }
}
J
"$DESKTOP_JAVA/bin/javac" -d "$d" "$d/Yields.java" || exit 1
for how in + -; do
  NODE_FLAGS="--require=$here/yields.cjs" "$here/../java.sh" "-XX:${how}UseWasmJIT" -cp "$d" Yields > "$d/out" 2> "$d/err"
  grep -q '^300000$' "$d/out" || { echo "Yields did not run"; head -5 "$d/err"; exit 1; }
  asked=$(sed -n 's/^yields //p' "$d/err" | sort -n | tail -1)
  # The ticker arms the poll 50 times a second: some hundred questions in all.
  [ -z "$asked" ] || { echo "300,000 exceptions asked the host $asked times (UseWasmJIT$how)"; exit 1; }
done
echo "ok: 300,000 exceptions ask the host nothing"
