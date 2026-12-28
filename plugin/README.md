# orivon-jvm-wasm

Run a Java program, a `.jar` nobody changed, in a web page: OpenJDK 27 compiled to WebAssembly, and the plugin of
`orivon-sdk` that ships it with your site.

A normal web page cannot open a socket or keep a file system. [Orivon](https://github.com/OrivonBrowser) is a browser
that can give a site those, once the person who opened it agrees. Your Java program has the sockets and files your site
is granted, and nothing else. It does not run in other browsers.

Before you ship, read the [Licence](#licence): the site you publish distributes OpenJDK, which is under the GPL.

## Using it

```bash
npm i -D orivon-sdk orivon-jvm-wasm
```

Put your jar in the project and run:

```bash
npx orivon-sdk init     # asks what the page shows and what network the program needs
npx orivon-sdk start    # try it in Orivon
npx orivon-sdk build    # the site, in dist/
```

`init` also takes a Maven or Gradle project whose build makes the jar. `npx orivon-sdk init hello --template java-console` (or
`java-server`) writes a project to start from. `npx orivon-sdk check` names what would fail in the tab. Or use it from code, in one of
three ways.

**Your code already starts Java.** `spawn('java', ['-jar', 'app.jar'])`, `execFile`, `exec`, a path ending in
`/bin/java` and `process.env.JAVA_HOME` work unchanged in a plain page and in an Electron app's main process. A line
given to `exec` may hold quotes, `$JAVA_HOME`, `NAME=value`, `cd folder &&` and `2>&1`; a pipe or another shell
operator around Java is refused by name. `spawnSync` and `execSync` of Java are refused: a page cannot wait for it.
Code in a forked child or a `worker_threads` thread cannot start Java; start it from the page.

**Your code is new.** `import { java } from 'orivon-jvm-wasm'`:

```js
const child = java(['-jar', 'app.jar'], { cwd, env, windows: element })
```

A `ChildProcess`. Descriptor 3 is `child.stdio[3]`; with `windows` the program's windows are drawn in the element.

**You have no code.** In `package.json`:

```json
"orivon-jvm": { "jar": "app.jar", "show": "console" }
```

`show` is `"console"` (a terminal), `"window"` (the program's windows), or the address of a page the program serves,
such as `"http://localhost:7657/"`, which the site shows in a frame. In a `console` page, Ctrl+D on an empty input line ends the program's input. The frame asks `net.listen` on that port and
`web.embed` of it for the app's own server, and loads it as `http://app.localhost:<port>`.

`spawn` answers a child with its `pid` at once, as on a computer. The first start in a page reads and unpacks Java's
largest file and copies the writable files before the program runs; `'spawn'` comes then.

## What your visitor meets

Orivon asks once for what the site needs: its private files, and the network you wrote. Until that is allowed nothing starts,
and the page of a project with no code says so and names the key beside the address, where it can be allowed later. In a site
with its own code or an Electron app, the child ends with that sentence as its `error` (code `ENOENT`, `orivonCode` `denied`). The no-code page
also says what went wrong: a start that failed, Java's exit code, and the program's last lines.

A site with Java is about 60 MB, 25 MB when the server compresses. With the site on the same computer, the first line of a small
program came 1.4 to 1.6 s after Java was started on a first visit and after 0.5 to 1.3 s from then on, and the tab held 300 to 570 MB.

## Settings

In `"orivon-jvm"` of `package.json`; the options of `plugins["orivon-jvm-wasm"]` in `orivon.json` win.

| Key | What it says |
|---|---|
| `jar` | The jar the page runs |
| `jars` | Further jars, or folders of jars, to ship |
| `files` | Files and folders the program reads, shipped beside the jars at the same path from the project, read-only. `{ "path": "data", "writable": true }` copies them to the site's own files the first time, where the program may change them. A link that leads out of the project stops the build |
| `args`, `vmArgs` | Arguments of your program; options of `java`, after the defaults and before yours |
| `net` | The `net` of your manifest: only what you write is asked |
| `single` | `true` for a program that must not run twice over the same files: a second tab of the site says so and starts nothing. With no code only; your own code asks `navigator.locks` |
| `nativeLibraries` | Your own libraries for `System.loadLibrary` (below), or `"optional"` for a jar that holds native libraries it does without |
| `modules` | Java modules the jars need and do not name, such as `jdk.localedata` |

The jars shipped are those you name, those your code names as strings ending in `.jar`, and each jar a `Class-Path`
of theirs names; with none of these, the jars at the top of the project. A class file newer than Java 27 stops the
build, and so do native libraries unless `nativeLibraries` says they are optional.

## Native libraries

A jar's own library for Linux, Windows or macOS cannot run in a page. Build it from its sources for this Java and list it:

```bash
# with the compiler kit orivon-wasix (releases of orivon-shim) on PATH, or in KIT
node_modules/orivon-jvm-wasm/source/scripts/jni-lib.sh libfoo.so foo.c -Iinclude
```

```json
"orivon-jvm": { "jar": "app.jar", "nativeLibraries": ["libfoo.so"] }
```

The site then ships each at `/usr/lib/<name>.so` and starts the program that loads libraries (nearly twice as long to
start, and larger). Java finds it by name, also for a jar that carries its Linux library and unpacks it
(`source/notes/jni.md`). `build` names the libraries of a jar that are not listed.

## What a site downloads

The browser takes no site file over 64 MiB and the whole Java runtime image is about 157 MB, so a site ships only the modules
its jars name (and what those require), found from the class files with no JDK. `build` lists them. A class the program loads
by a name it builds as it runs, or formats for languages other than English (`jdk.localedata`), needs `"modules"`. A site
with a small console program is about 60 MB (25 MB compressed): the runtime image 31 MB, `java.wasm` 12 MB; one with a
Swing window is about 53 MB (38 MB compressed), its larger image shipped packed.

Java starts with `-XX:+UseSerialGC -Xmx512m -Xss1m -XX:-UsePerfData`; your own options win.

## Windows

Swing, AWT and JavaFX 27 programs show their windows in the page, with the mouse, the keyboard, touch and text the browser
composes. JavaFX is part of Java here: a program that carries JavaFX's jars gets this one in their place, on Orivon's
processor, and may use its inner packages as it could from the class path. Letters are DejaVu Sans, Serif and Sans Mono,
which have Latin, Greek and Cyrillic, and Arabic and Hebrew in part; a program can bring other fonts in its jar.

What a page does not have, and what the program is told:

| Asked for | What happens |
|---|---|
| `java.awt.Robot` | `AWTException`; JavaFX's own `Robot` works on the program's windows |
| `java.awt.Desktop`, `SystemTray`, `Taskbar` | `isDesktopSupported()` and the like say `false`, and `UnsupportedOperationException` for who asks all the same; JavaFX's `showDocument` too |
| Printing | No printers: `PrinterException: No print service found`. `StreamPrintService` writes PostScript |
| Sound (`javax.sound.sampled`) | No mixers, and `IllegalArgumentException` for a `Clip`; `Toolkit.beep()` beeps |
| `WebView`, `javafx.scene.media` | The classes are not there: `NoClassDefFoundError` |
| 3D in JavaFX | `Platform.isSupported(ConditionalFeature.SCENE3D)` says `false`, and 3D shapes are not drawn |
| Dragging into or out of the page | Setting a `DropTarget` is no error and nothing is dropped; `InvalidDnDOperationException` for a drag of AWT's. JavaFX drags within the program |
| Cursors of its own, window icons, `SplashScreen` | The default cursor; no icon; `getSplashScreen()` is `null` |
| The GTK look | Metal, Nimbus and Motif are there; the system's look is Metal |
| Caps Lock's state | `UnsupportedOperationException` |
| The clipboard | Text only. What was copied elsewhere is there once the user has pasted it with the keyboard |

Pictures are drawn without a graphics card and sent to the page whole or in part. A window of 1280x800 redrawn whole came
to 48 to 55 pictures a second in a tab of a computer with four cores, a part of it to 60. A screen of two pixels to one of
the page's asks for four times as many, and got 13: `-Dsun.java2d.uiScale.enabled=false` in `vmArgs` has Java draw one for
each of the page's there too, faster and less sharp.

## Building against your own Java

`ORIVON_JVM_DIST=<folder>` takes `java.wasm`, `jdk/`, `jspawnhelper.wasm`, `jdk.json` and `THIRD-PARTY-NOTICES` from a
folder you built.

## Licence

The plugin and the page part are MIT. The program, `dist/java.wasm` (and `java-pic.wasm`), is **GPL-2.0-only** as a whole:
OpenJDK's virtual machine carries no Classpath Exception and is linked into it. The class library in `dist/jdk/` is GPL-2.0
with the Classpath Exception, which lets your program's jar run on it under your own licence.

A site you publish distributes these files to its visitors. `build` puts into every site, beside the program,
`THIRD-PARTY-NOTICES` (the licence texts and notices), `SOURCE.txt` (which licence each part is under and where the exact
source is) and `LICENSE.orivon-jvm-wasm.txt`, and `check` fails without them. Keep them in the site. Whether naming the
source is enough for your case, or you have to serve it yourself, is a question for a lawyer.
