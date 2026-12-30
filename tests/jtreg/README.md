# OpenJDK's own tests

- `run.py`: 325 chosen tests without jtreg, quick, no root. Its head explains it.
- `all.sh <suite> <k> <n>`: any of them under the real jtreg, as shards. Its head has the settings. Linux, root (it mounts), 4 GB of disk.

```bash
export DESKTOP_JAVA=... JAVA_WASM=<dist>/java.wasm JAVA_HOME_IMAGE=<dist>/jdk SHIM=<checkout, after npm ci> JTREG_ROOT=<folder>
tests/jtreg/all.sh hotspot/jtreg/compiler 0 24          # out/hotspot_jtreg_compiler-0-24.tsv: suite, test, result, seconds, reason
tests/jtreg/all.sh hot:hotspot/jtreg/compiler 0 24      # every method compiled at its first call
LAUNCH_TAB=1 ORIVON=... tests/jtreg/all.sh jdk/:tier1 0 32       # each start is a program in a tab of Orivon
tests/jtreg/whole/natives.sh; JAVA_WASM=<dist>/java-pic.wasm tests/jtreg/all.sh hotspot/jtreg/runtime/jni 0 1     # with the tests' C libraries
```

The first run builds jtreg from its pinned source (a JDK 17 to 25: `JTREG_BUILD_JDK`) and takes the tests from the source `deps.json` pins.
Another program needs another `JTREG_ROOT`; two at once on one machine need `unshare -m` before each.

## How it is arranged

Our program sees one folder as `/`, so `$JTREG_ROOT/jt` is mounted at `/jt` and a path means the same inside and outside (`whole/setup.sh`).
jtreg starts `/jt/jdk/bin/java`, which outside is `whole/java.sh` and inside our program. Desktop Java compiles, and judges what ours does not pass:
a test it fails too is `desktop`, no answer. `javac`, `jar` and the like are scripts there, since a test may start them from the JDK it tests.

A flag ours does not have is ignored (`-XX:+IgnoreUnrecognizedVMOptions`), and in `compiler/` the tests that ask for C1, C2 or a debug build run too:
they are there to break a compiler, and ours is one. Those that then ask HotSpot's compiler what it did cannot pass: `whole/left-out.txt` names them, with the reason.
