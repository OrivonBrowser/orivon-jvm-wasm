# Libraries in C and C++ that a jar brings along

Java finds the functions of a library with `dlopen` and `dlsym`. Only a program built with `ORIVON_BUILD=pic` can load a
file (`ORIVON_BUILD=pic scripts/dist.sh dist-pic`); the `eh` build answers that it loads none.

## Building one

```bash
scripts/jni-lib.sh libfoo.so foo.c -Iinclude                      # C
scripts/jni-lib.sh libbar.so bar.cpp util.cpp                     # C++, with its own C++ runtime
JNI_INCLUDE=$JAVA_HOME/include scripts/jni-lib.sh libz.so z.c -L deps/lib -lz
```

It needs the orivon-wasix kit and the `jni.h` of a desktop JDK. A library written for Linux compiles unchanged, unless it uses
assembly or the processor's own instructions (SSE and NEON are read from `simde`, which may need `-U__SSE2__`). What it takes
from the C library it takes from Java's program; nothing else of the program is exported to it on purpose.

## How it is found

The site ships the file and Java looks for it as on Linux, in `java.library.path` (`/usr/java/packages/lib`, `/usr/lib64`,
`/lib64`, `/lib`, `/usr/lib` unless `-Djava.library.path` says otherwise) and at the path the program gives `System.load`.

A jar often carries its Linux library, writes it to a temporary file and calls `System.load` on it. A file that is a Linux,
Windows or macOS binary is not loaded: Java looks in `java.library.path` for the longest end of its name that starts with
`lib` (`sqlite-3.55-<uuid>-libsqlitejdbc.so` is `libsqlitejdbc.so`) and loads that WebAssembly build instead. Without one the
`UnsatisfiedLinkError` names the file it wants. A name with no `lib` in it (JNA's `jna1234.tmp`) is looked for as it is.

`System.mapLibraryName` gives `libfoo.so`, so a jar whose loader looks in its own resources for `Linux/wasm32/libfoo.so`
finds what was put there.

## Examples

`tests/jni/` holds a C library (`Basic`), a C++ one (`Cpp`), a carried Linux library (`Unpacked`), and the builds of
sqlite-jdbc's and snappy-java's libraries (`Sqlite.native/build.sh`, `Snappy.native/build.sh`).
