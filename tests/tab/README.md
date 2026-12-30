# Any Java test in a real tab of Orivon

`tests/launch.sh` and `tests/java.sh` run Java on the WASIX host in Node. With `LAUNCH_TAB=1` the same call runs the same program
in a tab of Orivon, and what calls them needs no change:

```bash
export ORIVON=<a checkout of the browser, after node scripts/build/build-e2e.mjs>  LAUNCH_TAB=1     # and what run.sh needs
tests/run.sh lang net                                   # areas
JAVA_WASM=$PWD/dist/java-pic.wasm tests/run.sh jni      # the program that loads libraries
tests/jtreg/run.py jdk/java/net                         # OpenJDK's tests
tests/launch.sh <root> 100 -cp @APP@ Main               # one program
FUZZ_CMD=$PWD/tests/java.sh tests/fuzz/fuzz.sh 1-60     # random programs, JAVA_ROOT as java.sh says
node tests/bench/run.js --engine "tab=$PWD/tests/java.sh"
```

Standard output, standard error, the exit status (124: the time ran out) and the files left in `<root>` are what a run in Node gives.
Status 125 with a line `[tab] ...` on standard error is the tab itself: its page or a Worker died, or Java did not start. That is a finding.

## What happens

The first call starts `serve.mjs`, which opens Orivon as the browser's own end-to-end tests do (headless; as user `orv` where the
caller is root, since Electron refuses root) and keeps it open. It ends 60 seconds after the last call, or at
`node tests/tab/client.mjs --stop`. `--count` says how many programs ran, how many tabs were opened and how many died.

Each tab is a site of its own, on an origin of its own, with what a site that ships Java has: the program and the files of the JDK pinned and
served by the browser (`lib/modules` packed), cross-origin isolation, the site's sandbox and content policy, the shell and tools of the shim
at `/orivon-programs/`. It holds the grants a test may need: TCP and UDP on loopback both ways from port 1024 up, servers on every address,
multicast, files with no limit. It does not ask for more programs than a site gets by itself (64).

A program's `/app` is made of files the site ships, read-only; the rest of `<root>` are the site's own files, removed before the next
program starts. A tab runs 20 programs one after another, so what one leaves behind in the page meets the next.

| Setting | |
|---|---|
| `LAUNCH_TAB_FRESH=1` | a new tab for this program alone |
| `TAB_MAX` | tabs at once (the processors less one); more callers wait their turn, and that time does not count as the program's |
| `TAB_RUNS`, `TAB_IDLE` | programs a tab runs (20), seconds without a call before the browser closes (60) |
| `TAB_APP=own` | `/app` in the site's own files, which the program may change |
| `TAB_LEFT_MB` | a larger file a program leaves is named in the log and not copied back (256) |
| `TAB_LOG=<file>` | a line about each run: status, time, tab, memory |
| `TAB_SANDBOX=1` | Chromium's own sandbox on, as every visitor has it: the browser's end-to-end tests turn it off. A tab's private memory then has a limit (8 GB on many computers), mapped memory counted, touched or not |
| `TAB_USER` | the user the browser runs as where the caller is root (`orv`) |

`TAB_MAX`, `TAB_RUNS`, `TAB_IDLE` and `TAB_SANDBOX` are read when the browser opens: stop it first to change them.

## In shares, and on other machines

`tests/tab/shard.sh <what> <k> <n>` runs the k-th of n shares of any set: areas, OpenJDK's tests, random programs, a script of `tests/`; its head
lists them. It exits 0 whatever the answers are, and stops the browser at its end. `.github/workflows/tab.yml` runs it on Linux (x86-64 and ARM),
Windows and macOS, by hand or for a push to `try/**`, where `tests/tab/try.json` says what: `{ "what": "run:lang jtreg:jdk/java/net", "shards": 2, "os": "macos-latest" }`.

The scripts need bash 5, GNU's tools and `flock` (macOS: `brew install bash coreutils gnu-sed grep flock`). Windows has them not: there `replay.mjs`
runs, with Node alone, what a run elsewhere kept. `KEEP=<folder> tests/tab/shard.sh <what> 1 1` runs a set in Node and keeps what each start was
given and answered; `node tests/tab/replay.mjs <folder> <k> <n>` runs those starts in tabs and holds output and status to it.

## The machine

- Multicast needs a network card with a private address (192.168.*, 10.*, 172.16-31.*): the browser counts no other. A cloud machine may have none:
  `ip link add v0 type veth peer name v1; ip addr add 192.168.77.2/24 dev v0; ip link set v0 up; ip link set v1 up`.

## How many at once, and what a start costs

Measured on a 4-core cloud machine with 15 GB that two other jobs kept busy (load 20 to 47), 27 short programs, tabs open already:

| Tabs | Time for the 27 | First output, median | Memory left |
|---|---|---|---|
| 1 | 86 s | 1.4 s | 13.0 GB |
| 2 | 67 s | 2.1 s | 11.4 GB |
| 3 | 68 s | 3.0 s | 9.9 GB |
| 4 | 53 s | 3.2 s | 9.6 GB |
| 6 | 58 s | 5.6 s | 5.0 GB |

So 3 (the default) or 4 on 4 cores, and no more. On the quieter machine a call for a small program took 1.1 s whole once its tab had run one, and the
first call 17 s: the browser 6 to 8 s, the tab with Java unpacked 3 s, the first start in it 3 s. A tab's process holds 500 to 770 MB after a run.
Callers on one machine with the same version of these files share one browser, and so its tabs; `TAB_STATE=<folder>` gives a caller a browser of its own.

## Where to look

- `<root>/../tab.log`: for each run its time, its tab, the memory of the tab's process, the page's console and the browser's log.
  `tests/run.sh --keep` keeps it beside `out` and `err`.
- `/tmp/orivon-tab-<user>-<version>/`: `serve.log`, and `runs.jsonl` with one line for each run.

## What differs from Node

- The working folder is `/orivon/app/work`, the site's own spelling of `/work`; both name it.
- The environment, the options and the limits of time are those of a run in Node.
