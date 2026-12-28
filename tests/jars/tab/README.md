# tab: one jar that does what a page alone cannot

`Main.java` serves HTTP, dials a server by TCP and UDP, starts a second Java and writes a file, one command each and all at once.

| Command | What it does |
|---|---|
| `build.sh <folder>` | Makes `tab.jar` there, for Java 17, with the desktop `javac` |
| `node run.mjs $DESKTOP_JAVA/bin/java -jar tab.jar` | What desktop Java answers beside the test's server |
| `FILE=/note.txt node run.mjs node --experimental-wasm-exnref $SHIM/scripts/wasix-run.mjs --dir <root> --argv0 /usr/lib/jvm/orivon/bin/java <root>/usr/lib/jvm/orivon/bin/java -jar /tab.jar` | The same on the WASIX host, `<root>` holding a built JDK and the jar |

In a tab of the browser: `test/node-runtime/e2e-jvm-jar-java.test.ts` there, with `ORIVON_JVM_DIST=<dist>` and
`ORIVON_JVM_JAR=<tab.jar>`; `e2e-jvm-jar.test.ts` beside it runs the same cases with a stand-in in C.
