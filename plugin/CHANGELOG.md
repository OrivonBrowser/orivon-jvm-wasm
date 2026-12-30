# Changelog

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
