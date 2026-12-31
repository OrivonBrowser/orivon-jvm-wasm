# Changelog

## 0.1.3

### Mended
- **Wrong data in a site's own C++ library**: where the last thing a function does is to hand on a struct by value, the function called could read other bytes. Build each C++ library again with this version's `scripts/jni-lib.sh`. Object files and static libraries (`.o`, `.a`) in C++ that you built elsewhere with the compiler kit 0.3.0 are compiled again too, with `-fno-optimize-sibling-calls`: the script links them as they are
- A tab that is full of threads: one thread too many is an `OutOfMemoryError` again. In 0.1.2 Java ended in half of the tries, for want of memory of its own
- A program that is nearly out of the tab's memory while its methods get hot goes on, interpreted where the compiler finds no room. In 0.1.1 and 0.1.2 Java ended with "out of memory in the wasm jit"
- `java -m jdk.httpserver` starts, and so do `jdk.jshell`, `jdk.jartool`, `jdk.jfr` and `jdk.jstatd`: the modules name their main class again
- A Java that is started right after one that ended with hundreds of threads waits for its room, five seconds at most, and no longer ends with "Could not reserve enough space for object heap"
- A program gets the module `jdk.incubator.vector` only when it asks for it with `--add-modules`, and the warning that comes with it, as on desktop Java
- The release at the end of a drag, by mouse or finger, has a click count of 0, as on a desktop

### Faster
- An access by a `VarHandle` whose result nobody uses, as `COUNT.getAndAdd(this, 1)`

## 0.1.2

### Faster
- Loops over direct buffers, `MemorySegment` and `VarHandle`: 3 to 11 times. A place in the code that sees several kinds of segment stays as slow as it was
- Throwing and catching an exception takes about half the time it took in 0.1.1, less than in 0.1.0
- Copying a few elements of an array

### Mended
- An app that looks for Java before it starts it finds it: `process.env.JAVA_HOME` names a folder that is there, with `bin/java` and `release`, and `which java` answers
- A Java that starts `java` by its name, found on the `PATH`, no longer ends with "Failed setting boot class path"
- Calling a method that a class should have but lacks throws `AbstractMethodError`; it ended Java
- A path that goes through exactly 40 symbolic links is taken, as on Linux
- A debugger or an agent that asks where the program stands when an exception is caught is given the line that catches it, not the line that threw it

### With orivon-shim 0.15.0 or later
- A library whose class loader is gone is unloaded: loaded again, it starts anew
- A thread of a site with native libraries takes some 15 MB of the tab, not 35
- Small prints and small reads and writes in a tab cost what they cost in Node, a tenth of a millisecond at most
- A folder that is being listed no longer names a file deleted meanwhile, and `System.nanoTime()` is one clock for all threads

### Changed
- Built with the compiler kit 0.3.0

## 0.1.1

### Faster
- Reading a direct buffer byte by byte (5 times), and `hashCode()` of plain objects and look-ups in a `HashMap` by a sixth. Most other code runs as fast as in 0.1.0; making and catching an exception takes half as long again
- A call of a C function that takes or gives a `float`, a `double` or many arguments no longer goes through JavaScript: a third of the time
- `Runtime.availableProcessors()` and `Math.fma`, 40 times and more
- A thread of a site with native libraries starts in a third of the time

### Mended
- **A crash** of programs whose threads compile the same loop at the same moment
- A tab stopped for good after some 33,000 calls through `java.lang.foreign` or JNI with a `float` or a `double`
- A library that is loaded, a native method called for the first time and a function made for C to call no longer wait for ever while another thread only computes
- Locks stayed taken after a `StackOverflowError`; deep recursion and methods with very many variables no longer end Java
- Memory of compiled methods whose class is gone is used again: a program that loads classes for hours no longer grows
- Whole stacks: thread dumps, `Thread.getAllStackTraces`, `ThreadMXBean`, debuggers and JNI's `FatalError` show every frame
- Replaced classes (agents, a debugger's hot swap) take effect in loops already running
- Unions by value in `java.lang.foreign`; `com.sun.security.auth.module.UnixSystem`; some 200 more C functions found by `Linker.defaultLookup()`
- C++ streams in native libraries, and libraries with a class named like one of the virtual machine's
- G1 and Parallel: hot methods are compiled with them too
- A misaligned atomic access of `Unsafe` throws an exception and no longer ends the program
- A Java started by a Java takes 512 MB, as the first one does; `-Xmx2g` and more start with the 1,900 MB there can be, and say so
- The order of memory on processors that are not x86: final fields, a thread's state, fields resolved by another thread. Not yet shown on such a computer

### Windows
- AWT's menus and popup menus, drags within the program, transparent windows, cursors of the program's own, the state of Caps Lock
- `List`, `Choice` and `ScrollPane` of AWT answer keys, clicks and the wheel as on a desktop
- JavaFX shapes Arabic and Indic text; tooltips and changed scenes keep their place

### Pages
- One who allows the network and not the files is told what is missing; another browser is told that the site needs Orivon
- The console page follows the program's output; a slow network is told
- `vmArgs` that are no options and `java` behind another shell command are refused by the build or by name

## 0.1.0

The first release.
