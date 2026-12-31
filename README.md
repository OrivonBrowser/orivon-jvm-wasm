# orivon-jvm-wasm

Java programs inside a web page. A website ships an ordinary `.jar`, one nobody changed or rebuilt, and it runs in the
visitor's browser tab with real network sockets and real files.

A normal web page cannot open a socket or keep a file system. [Orivon](https://github.com/OrivonBrowser) is a browser
that can give a site those, once the person who opened it agrees. This project is Java for such a site, from Orivon 0.2.1 on
(a computer with an ARM processor needs `orivon-shim` 0.14.1 or later):

- **OpenJDK 27 compiled to WebAssembly**, the format browsers run: one program, `java.wasm`, and the files Java reads
  (`lib/modules`, about 120 MB before compression).
- **Built with Orivon's WASIX C library** and run on Orivon's WASIX host, which gives a program in a page threads,
  sockets, files, signals and other processes, as Linux does.
- **A plugin of `orivon-sdk`** that puts it in a site. Code that already does `spawn('java', ['-jar', 'app.jar'])`
  keeps working.

It starts from [browser-jvm](https://github.com/PhiTux/browser-jvm), which compiled OpenJDK with Emscripten and so had
neither sockets nor processes.

## Using it

The plugin is in `plugin/`. `plugin/README.md` says how a project uses it, and `notes/docs/java.mdx` what a Java
program sees there and how that differs from desktop Java. The npm package is `orivon-jvm-wasm`: a GitHub release
publishes it ([`packaging/RELEASE.md`](packaging/RELEASE.md)).

## Building it

```bash
export JV_ROOT=<a folder with about 10 GB free>  KIT_ARCHIVE=<orivon-wasix-0.3.0-linux-x64.tar.xz>
bash scripts/dist.sh dist        # fetches the pinned sources, patches them, builds java.wasm and dist/
```

The compiler kit is `orivon-wasix`, from the releases of `orivon-shim`: `dist.sh` builds only with the archive whose SHA-256
`deps.json` pins. On a 4-core Linux x64 machine a build from
clean sources takes about 12 minutes.

## Testing it

The programs in `tests/` are judged by desktop Java of the same release: what each prints is recorded once on the real
JDK, and ours must print the same.

```bash
export DESKTOP_JAVA=<a JDK 27> SHIM=<a checkout of orivon-shim> JAVA_WASM=$PWD/dist/java.wasm JAVA_HOME_IMAGE=$PWD/dist/jdk
tests/run.sh lang net threads     # one or more areas; `all` for every one
tests/jtreg/run.py                # OpenJDK's own tests, a chosen list
```

`notes/docs/docs-table.json` holds a count written from such a run.

## Where things are

| Path | What it is |
|---|---|
| `deps.json` | Every source with its hash, and where code taken from others comes from |
| `patches/` | What is changed in OpenJDK and OpenJFX, applied in order |
| `port/` | What is added to them: the build, the C code, the compiler of hot methods (`jit/`), windows (`awt/`, `javafx/`) |
| `scripts/` | `sources.sh` fetches and patches the sources; `dist.sh` builds everything |
| `plugin/` | The `orivon-sdk` plugin and what it puts in the page |
| `packaging/` | The npm package and its notices |
| `tests/` | Programs whose answers desktop Java gives |
| `notes/` | The page for developers, the licences, measurements, faults found in the host |
| `INTERFACES.md` | What the parts agree on |

## Licence

Parts have different licences; `notes/licences.md` lists each shipped file.

- `java.wasm` is built from OpenJDK and the compiler kit's libraries. HotSpot, OpenJDK's virtual machine, is
  **GPL-2.0-only**; the Java class library is GPL-2.0 with the Classpath Exception, which lets programs under other
  licences run on it. **Whoever distributes these files, a website included, has the GPL's duties, the offer of source
  among them.**
- `patches/` and `port/` change or extend OpenJDK and come in large part from browser-jvm: GPL-2.0, with the Classpath
  Exception where a file says so (`LICENSE.GPL-2.0-CE`).
- `plugin/`, `packaging/`, `scripts/` and this project's tests are MIT (`LICENSE`). `tests/bench` and `tests/fuzz` come
  from [WjASM](https://github.com/Scorbutics/WjASM), MIT; `tests/jit` comes from browser-jvm, GPL-2.0.

OpenJDK and Java are trademarks of Oracle. This project is not connected with Oracle.
