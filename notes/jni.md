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
from the C library it takes from Java's program, which exports that, JNI and nothing else (`port/trim_exports.py`).

The library calls its own inline functions and templates (`scripts/own-functions.mjs`, which needs Node). One linked without
`jni-lib.sh` may get the first loaded library's in their place, and then the C++ streams work once and never again.

Every function of it with a C name has its place in the table of functions from the time it is loaded (`scripts/looked-up.mjs`). In a
library linked without `jni-lib.sh` a function gets it when Java first looks it up, and the host makes that wait for every other thread: about
10 ms beside one that computes in Java, and until it returns beside one that computes in C.

A library that carries libffi (JNA) takes `-lffi`, the kit's: its calls then go through Java's own way
(`port/jit/wasmJitCalls.cpp`). A static C++ library (`-lfoo`, `foo.a`) needs no `-lc++` beside it where a source is C++.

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
sqlite-jdbc's, snappy-java's, lz4-java's, zstd-jni's, jansi's and JNA's libraries (`<Name>.native/build.sh`, what each needs in it).
JNA looks for its library only with `-Djna.nosys=false`. A `Structure` with a `long` or a `double` needs `super(ALIGN_MSVC)`: JNA does
not know this processor and would align them to 4, where C here has 8. Netty finds no library for `epoll` and uses NIO.

Object files and static libraries that another build made (`.o`, `.a`) are compiled with `-fno-optimize-sibling-calls` where they are C++, as jni-lib.sh does itself: the compiler of the kit
0.3.0 else hands on a struct by value from a frame that is given back, and the function called reads other bytes (tests/jni/CppLastCall).
