# The plugin's sites, opened

`plugin/tests` tests the plugin's code. What is here opens sites that were built with it, in Orivon.

| Path | What it does |
|---|---|
| `open.test.ts` | Opens built console sites and prints what each page showed; can type lines, hold the browser still, measure memory |
| `console.test.ts` | The console page with 10 MB of output, input, errors and a phone's size |
| `visitor.test.ts` | A slow network, a download that breaks off, a second visit offline |
| `probe.test.ts`, `starts/` | Every way to start Java from JavaScript: `starts/` is a site, `starts/oracle.mjs` runs the same cases in Node with desktop Java, `probe.test.ts` in a tab, `starts/diff.py` holds one to the other |
| `released.mjs` | The same sites in an Orivon that was released, by its own window |
| `modules/` | Small programs that each need a module of Java in another way, on the Java the plugin makes for them |

A `.test.ts` needs the browser's own helpers: copy it into `test/node-runtime/` of a built checkout of Orivon. The head of each file says what it reads from the environment.
