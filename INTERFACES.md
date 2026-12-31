# What the parts agree on

The program, the port, the plugin and the host are built to these.

## J1. Code made while a program runs (`orivon-shim`, module `orivon_32v1`)

```c
#define ORV(name) __attribute__((import_module("orivon_32v1"), import_name(#name)))
ORV(code_slots)   int code_slots(int count);
ORV(code_fill)    int code_fill(int first, int count, void *function);
ORV(code_install) int code_install(const void *bytes, int length, const unsigned *imports, int import_count, const unsigned *slots, int slot_count);
```

- `code_slots`: `count` new slots at the end of the function table, at the same numbers in every thread, present and later. The first number, or a negative errno.
  It may wait for the other threads once, as preparing a closure does: a program reserves all it needs at its start.
- `code_fill`: puts one function of the program in `count` slots of **the calling thread's** table. A slot of `code_slots` holds nothing in a thread until that thread fills it. The host gives a thread's table the slots only when `code_fill`, `code_install` or a closure names one: a module that writes into slots by itself first names the last of them with `code_fill`, else the host instantiates it a second time.
- `code_install`: compiles the bytes and instantiates them **in the calling thread alone**, puts its exports `"0"`, `"1"`, ... into `slots[0]`, `slots[1]`, ... of that
  thread's table. It asks the kernel nothing and waits for nobody. Each thread installs for itself; what a slot holds before that (`code_fill`) is the program's way to learn it has to.
- The module may import, all from module `"e"`: `"m"` the program's memory; `"t"` its function table; `"0"`, `"1"`, ... functions, `"<n>"` being what the calling
  thread's table holds at slot `imports[n]`. Nothing else. It has no start function that suspends.
- The bytes may be freed or changed once the call returns. Pointers are unsigned: they may lie above 2 GB.
- Results: 0, or a negative errno in the sysroot's numbering: `-EINVAL` (not a module, or one that breaks the rules above; one console line says why),
  `-ENOMEM` (the engine has no room for more code), `-EFAULT` (a pointer outside the memory), `-ENOTSUP` (the program's table cannot grow).
- Atomic and bulk instructions of the module follow memory another thread grew, as the program's own do (`memory-bounds.ts`).
- The program is linked with `-Wl,--growable-table`: the kit's linker otherwise gives the table a largest size, and `code_slots` answers `-ENOTSUP`.
- `code_slots` waits until every running thread has repeated it, and one that computes without a host call holds it up: a program reserves before it starts threads. `code_slots(0)` is `-EINVAL`, and so is
  `code_fill` of an empty function or past the table's end. The host does not check that a slot came from `code_slots`: a wrong number overwrites a function of the program.
- A `call_indirect` inside installed code needs the exact type: the host allows other types only in the program's own calls.
- An install takes about 0.03 ms (Node) to 0.06 ms (Chromium) for 200 bytes and 0.12 ms for 20 KB: functions compiled together go into one module. Each live module holds about 18 KB.
- **Is it there?** `orivon_32v1.syscall(1000000)`, asked through that import and not through the C library's `syscall()`, answers a number that holds 8 (`& 8`). Without it nothing calls these, and Java interprets.
  The value 16 is taken: nothing here uses it.
  32 says that the host follows the files a program maps (the C library's own business).

## J2. Windows, over file descriptor 3

One two-way stream, made by the page (`stdio[3] = 'pipe'`). There are windows when the environment has `ORIVON_JVM_WINDOWS=1`; without it AWT is headless.
Little endian. Every message: `u32 length` of what follows the first 8 bytes, `u32 type`, then the payload. An unknown type is skipped by its length.

| From | Type | Payload |
|---|---|---|
| page | 1 SCREEN | `i32 width, i32 height, i32 scale`: the first message, and again at each change. `scale` is device pixels to a CSS pixel times 100; a message without it means 100 |
| page | 2 EVENT | `i32 data[10]`, `i32 units` (-1: no text), then `u16 text[units]`. `data[0]` the kind, `data[1]` the window, then as `WasmDisplay.java` numbers them |
| page | 3 PRESENTED | `i32 window`: more pixels may come. At once after a picture, but once a frame of the page for each window |
| Java | 17 COMMAND | `i32 op, window, a, b, c, d`, `i32 units` (-1: no text), then `u16 text[units]` |
| Java | 18 PIXELS | `i32 window, width, height, x, y, w, h`, then `w * h * 4` bytes RGBA, the rows of the changed rectangle without a gap |

Sizes and places in every message are in CSS pixels, except those of PIXELS: a window drawn at `scale` sends `width * scale / 100` by `height * scale / 100` of them, and the page draws them into the window's CSS size. Java may always draw at 100.
`op` 13 CURSOR with `a` 16 shows a picture of the program's own: `text` is its `data:image/png;base64,` address, `b`, `c` the hot spot. A MOUSE event has the keys that lock in `data[9]` and a KEY event in `data[7]`: 1 capitals, 2 numbers, 4 scroll, and 8 to say that the page knows.
An open menu of AWT's is a window of kind 0, with a number of its own, that the program's windows do not know of.
`op` 18 TEXT_INPUT (`a`: whether a field that takes text has the focus) lets the page show or hide a phone's keyboard; the page works without it.

Numbers of `op` and of the kinds of event: `port/awt/java.desktop/orivon/classes/sun/awt/wasm/WasmDisplay.java`. At most one PIXELS of a window is on its way: the next waits for PRESENTED.

## J3. What a site ships, and how Java is started

`orivon-plugins/orivon-jvm-wasm/` holds `java.wasm`, `jdk/` (the files Java reads at run time, chiefly `lib/modules`), `jspawnhelper.wasm`, `THIRD-PARTY-NOTICES`, and `jdk.json`:

```json
{ "version": "27.0.1.1", "home": "/usr/lib/jvm/orivon", "program": { "url": "java.wasm", "sha256": "<hex>" },
  "files": [ { "path": "/usr/lib/jvm/orivon/lib/modules", "url": "jdk/lib/modules", "sha256": "<hex>" } ] }
```

- A start is `child_process.spawn(<program url>, args, { argv0: '/usr/lib/jvm/orivon/bin/java', env: { JAVA_HOME, HOME, TMPDIR, PWD, ... }, cwd, stdio: [.., .., .., 'pipe'], inPage: { sha256, files } })`.
  The app's jars are in `files` too, read-only, at the path the app names them by.
- **A site's file holds 64 MiB at most** (Orivon's limit, and the SDK's), and `lib/modules` is larger. So an entry of `files` (never `program`, which `spawn` takes by its path in the site) may say `"gzip": true`: its `url` is then the packed file, its `sha256` still that of the unpacked one. The page unpacks it (`DecompressionStream`) to a `blob:` address and gives that to `inPage`. `scripts/dist.sh` leaves `lib/modules` uncompressed (the plugin reads it to leave modules out): 151 MB with JavaFX, 53 packed.
- Options J3 names do not reach a Java that a Java starts: a default that every Java needs belongs in the program itself.
- `files` lists all of `jdk/`, `lib/jrt-fs.jar` (Eclipse's compiler reads the classes through it) and `lib/jspawnhelper` among them. An app's files lie below `/orivon/app` for the page and at `/` for the program: the start gives `inPage.files` the first form, `jdk.json` keeps the second.
- The program is also a file at `<home>/bin/java`, so a Java program that starts `java.home/bin/java` finds it; `<home>/lib/jspawnhelper` is `jspawnhelper.wasm`.
- Every site carries `THIRD-PARTY-NOTICES`, `SOURCE.txt` (repository, commit, pinned sources, the compiler kit) and the plugin's licence beside the program; `build` and `check` fail without them.
- The start passes `inPage.ahead: true`, where the shim knows it and every file is one the site serves as it is (a program's Worker does not see what the page answers for a packed or copied file): the program's own Worker fetches, checks and compiles, and the page holds no copy. It sets `ORIVON_PREEMPT=0`: HotSpot looks for signals by itself, and the host's checks in every loop only cost time.
- `scripts/image.sh <modules> <out>` makes a smaller Java: `java.base` alone is 27 MB, 8 packed. The plugin does the same by itself for the modules a jar uses.
- Defaults the start adds before the app's own arguments, which win: `-Xmx512m -Xss1m`. The serial collector and no `UsePerfData` are the program's own defaults.
- Where the engine's own stack for a thread is used up (0.8 MB in a tab), the next call runs as a context with another: `-Xss1m` is about 12,000 calls of a simple method deep, as on a desktop.
- The plugin's settings, `"orivon-jvm"` in `package.json`: `jar`, `args`, `show` (`"console"`, `"window"` or the address of the program's own page), `single` (`true`: only one tab of the site runs the program), and `files`: paths and folders of the project that the program reads beside its jars, shipped as they are, read-only, at the path they have in the project. What the program writes goes to the site's own files; a file it wants to change is copied there first,
  once, when `files` says `{ "path": "...", "writable": true }`.
- A setting `nativeLibraries` lists the site's own libraries (`.so` files made by `scripts/jni-lib.sh`): each is shipped at `/usr/lib/<name>.so`, and the start then takes the `pic` program (`java-pic.wasm`, which `jdk.json` names under `pic`). The word `"optional"` in place of a list builds a site whose jar can do without its library.
- `process.env.JAVA_HOME` of the page names `/orivon/app/.orivon-jvm/java`, a folder `plugin/runtime/home.js` lays into the site's own files (`bin/java`, a script that says who starts Java; `release`; `lib`), and its `bin` is on the page's `PATH`: what looks for Java before starting it finds it. A Java that is started has `<home>` in both.
- The page's part answers `java`, any `.../bin/java` and `JAVA_HOME` in `child_process`, and exports `java(args, options)`.

## J4. The build

- The compiler is the kit `orivon-wasix-0.3.0` (0.1.0 gives memory out twice in a program with threads: never build with it), `ORIVON_BUILD=eh`: no `fork`, no `dlopen`. JNI names are found through the table `port/gen_dlfcn.py` writes. This is the program a site gets.
- A second build, `ORIVON_BUILD=pic scripts/dist.sh <out>`, loads libraries with `dlopen`: only for a site whose jar needs one, since it takes a third longer to start (1.2 s against 0.9 for Hello), starts a thread up to five times slower and is larger (17.2 MB against 13.0). A jar's own Linux library is answered by the site's build of it, found by name in `java.library.path` (`notes/jni.md`). The host gives its table there: no `--growable-table`.
- OpenJDK is told it builds for Linux with musl on `wasm32` (`--openjdk-target=wasm32-orivon-linux-musl`, `OPENJDK_TARGET_OS_ENV` `linux.orivon`). In its C and C++ code `__wasm__` says what depends
  on the processor and `__orivon__` what depends on this system. `__EMSCRIPTEN__` is never defined; a patch that tests it is rewritten to test one of the two, or dropped where our library has the call.
- `JV_ROOT` is where sources and builds are: `bootjdk/`, `jdksrc/`, `jfxsrc/`, `libffi/`, `fonts/`, `host/` (the native JDK), `build/` (the wasm one), `orivon-wasix/`. Its path is written into the build.
- `port/build.sh` stays the one way to build. `dist/` is what a release holds: J3's files.

## J5. The numbers of patches

`patches/openjdk/`: 0001 to 0006 came from browser-jvm and are changed in place where they name Emscripten. Later ones are numbered by what
they change: HotSpot from 0100, the class library's native code 0200, the compiler of hot methods 0300, windows 0400, JNI 0500, the start 0600,
the network 0700, files 0800, each up to 99 more. From 1000 on they are numbered as they were made: mends of what tests found, whatever they change.

## J6. What "it works" means

`tests/run.sh <area>` runs each program of `tests/<area>/` on Orivon's WASIX host and holds what it prints to `<name>.expected`, which desktop Java of the same release printed (`tests/run.sh --record <area>`).
Beside it may stand `<name>.run` (a program that is all jars), `<name>.files/` (copied into the working folder), `<name>.stdin`; comments at a program's head say what it needs, and a last line `[exit N]` is its exit code. `JAVA_WASM` is our program and `JAVA_HOME_IMAGE` the folder that becomes `/usr/lib/jvm/orivon`. Expected output is never written by hand. A test prints facts, never numbers that change from run to run.
