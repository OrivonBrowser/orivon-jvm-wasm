# life: what a tab does to a Java in it

`build.sh <folder>` makes the sites, `run.sh <script>.mjs` runs a script in the browser; the heads of both say what they need. `ONLY=<pattern>` picks cases.

| Script | |
|---|---|
| `1-ends`, `1-files`, `1-starts` | every hang against every end, beside desktop Java; files cut short, locks; 50 starts |
| `1-workers <n> <dist>`, `1-workers-c <n> <dist>` | Workers left by ended programs; the second needs `ended.wasm` in the site (`EXTRA`) from `notes/host-faults/ended-program-leaves-workers.c` |
| `1-history` | back and forward, and the browser closed while programs run |
| `2-back <minutes>`, `2-asleep` | in the back, minimised; processes that stand still |
| `3-limits`, `3-full <small folder>` | limits of engine and host; a full disk and a full quota |
| `4-permissions` | refused, taken back, private window, proxy, tunnel |
| `5-hours soak\|churn\|bench <minutes>` | hours, a line a minute |
| `6-code` | compiled code in a tab: the memory of `leak.sh`, and `tests/jit/no-room.cjs` put into the page's Workers |
| `code.sh`, `disk/run.sh` | with the harness of `tests/tab`, beside desktop Java: compiled methods by the 100,000; 100,000 small files, a file past 4 GiB, an end beside a write |
| `7-heap`, `8-handles` | what the page's own heap keeps: under file and server work of `Soak`; after thousands of handles of `orivon.*`, with no Java |
| `leak.sh` | memory held by the code of classes that are gone, in Node (red) |
