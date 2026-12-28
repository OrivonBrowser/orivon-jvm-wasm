# The I2P router: what it asks of a system

I2P 2.14.1 (the newest release on 26 December 2026), from the project's container image `geti2p/i2p`, pinned by digest in
`examples/i2p/fetch.sh`, each file checked against `examples/i2p/SHA256SUMS`. The release's GPG signature was **not**
checked: i2p.net and the key servers are not reachable from the build machine. No Java Service Wrapper, no shell script.

## Start

```bash
examples/i2p/fetch.sh /some/where/i2p
cd /some/where/i2p
java -Xint -XX:+UseSerialGC -Xmx512m -Djava.awt.headless=true -Djbigi.enable=false \
     -Di2p.dir.base=/some/where/i2p -Di2p.dir.config=/some/where/data -jar start.jar
```

`start.jar` is made by `fetch.sh`: `examples/i2p/start/Start.java`, which calls `net.i2p.router.Router`, and every jar of `lib/`.
(`-jar lib/router.jar router` starts the router too, but router.jar's `Class-Path` lacks the console and the tunnels.)
The base folder is only read. The config folder is written: an empty one is filled from the base folder's `*.config`,
`hosts.txt` and `docs/`. The working folder does not matter.

## What could be measured here

The build machine does not resolve any reseed host, so the router cannot join the public network; nothing was done to
get around that. Two runs on desktop Java (Temurin 27.0.1.1, `-Xint -XX:+UseSerialGC -Xmx512m -Xss1m`, x86_64):

- **alone**: the image's own settings, no peers, 30 minutes;
- **small router**: `config/`, on `testnet.py`'s private network (six routers on 127.0.0.1, network id 99, one serving a
  test page), 59 minutes, one page fetched through the proxy each minute. Its load is far below the public network's:
  6 peers, 5 participating tunnels.

| | alone | small router |
|---|---|---|
| Java threads (native) | 75 (79 at most) | 81 at most |
| Deepest stack seen | - | 64 frames or more while starting (the sampler's cap), 17 idle; `-Xss1m` had no overflow |
| Resident memory, largest | 219 MB | 308 MB |
| Java heap in use after a collection | 18 MB | 18 MB |
| Open files and sockets | 74, of them 8 sockets | 67, of them 7 sockets |
| Console answers after start | 4 s | 3 s |
| Tunnels built and a page fetched | never | 95 s after start |
| Processor time | 19 s in 30 min | 89 s in 59 min: 28 s in the first 110 s, then 1.8% of one core |
| Processes started | none | none (no `execve`) |

- **Listens**: TCP and UDP on one port picked once from 9000 to 31000 (NTCP2, SSU2; all addresses); TCP 127.0.0.1:7657
  (console), 127.0.0.1:4444 (HTTP proxy, once client tunnels exist). With the image's settings also 7654 (I2CP) and 7658
  (eepsite); `config/` turns both off.
- **Dials**: TCP to every peer at any port; HTTPS to reseed hosts, ports 443 and 8443 (`reseed.tidepeers.org`,
  `reseed2.i2pgit.org`, `reseed2.i2p.net`, `reseed.kiota.ch`, `*.i2p-reseed.hosted-by.skhron.eu`,
  `i2p.ntp.poweredbyberlin.de`, `spiral.likogan.dev`, `reseed.sahil.world`, `i2p.diyarciftci.xyz`, `cubicchaos.net`,
  `coconut.incognet.io`, `banana.incognet.io`, `reseed.stormycloud.org`, `i2p.ghativega.in`, `reseed-pl.i2pd.xyz`,
  `reseed-fr.i2pd.xyz`, `www2.mk16.de`, `reseed.diva.exchange`, `i2p.novg.net`, `i2pseed.creativecowpat.net`,
  `reseed.onion.im`, `reseed.memcpy.io`); UDP 123 to `0.pool.ntp.org` to `2.pool.ntp.org`. It needs DNS.
- **Writes**: in 5 idle minutes, `router.ping` 6 times and one `routerInfo` file; `logs/`, `rrd/` (four 2 MB graph files,
  **mapped `MAP_SHARED` and `msync`ed**) and `router.config` otherwise. 9 MB of config folder after 20 minutes on the
  private network; a public netDb is larger (not measured).
- **Maps** `geoip/GeoLite2-Country.mmdb` (8 MB) read-only. The WASIX C library's shared mapping of a file is a copy that
  reaches the file at `msync`; it behaves for these (one program, its own files) and prints one warning line.
- **Native libraries** it loads on desktop: `jcpuid` and `jbigi`, both unpacked from `jbigi.jar` into the temp folder.
  Without them it runs: processor detection is skipped and big numbers are Java's `BigInteger`.
- **System calls**, 5 minutes of the small router (`strace -f`, 106832 calls, 46 kinds): clock_nanosleep 40417, futex
  34513, write 7111, read 3711, clock_gettime 3323, lseek 3148, close 2390, openat 2312, fstat 2297, rt_sigprocmask 1992,
  epoll_wait 1588, getpid 561, tgkill 560, rt_sigreturn 560, sendto 465, recvfrom 322, recvmsg 300, rt_sigsuspend 280,
  getdents64 260, stat 191, socket 78, getsockname 70, ioctl 66, mprotect 61, bind 60, sched_getaffinity 44, chmod 28,
  restart_syscall 26, sysinfo 16, fcntl 15, mmap 10, accept 7, gettid 7, getsockopt 5, shutdown 5, clone3 4, rseq 4,
  set_robust_list 4, prctl 4, madvise 4, exit 4, msync 4, access 2, utimensat 1, statx 1, uname 1. This is HotSpot on
  Linux, not our build; `tgkill`/`rt_sigsuspend` are the JVM's own.

## Big numbers, and jbigi

Java samples of the small router (JFR, `-Xint`, `-Djbigi.enable=false`):

| Where (first frame that names it) | first 120 s (2371 samples) | the rest of the hour (2053) |
|---|---|---|
| X25519, Java (`com.southernstorm`) | 58.1% | 13.2% |
| `java.math.BigInteger` | 23.2% | 0.0% |
| transports | 1.2% | 32.7% |
| JDK TLS and keys | 6.3% | 10.0% |
| ChaCha20/Poly1305/Noise | 0.3% | 10.4% |
| I2P library, router, tunnels, netDb | 6.4% | 29.6% |
| Ed25519, Java | 0.8% | 4.6% |
| Jetty and the rest | 3.7% | 3.9% |

Start-up is mostly filling key pools: X25519 keys (`com.southernstorm`, Java, **jbigi does not touch it**) and, through
`BigInteger`, Elligator2 encodable keys and ElGamal `YK` pairs. Once the pools are full `BigInteger` hardly shows.

`modPow`, same machine, ms each:

| modulus, exponent (bits) | Java `-Xint` | GMP 6.3 in wasm (our kit) | GMP native |
|---|---|---|---|
| 2048, 256 | 56.4 | 3.76 | 0.24 |
| 2048, 2048 | 428 | 28.4 | 1.81 |
| 4096, 4096 | 3141 | 158 | 13.8 |

Whole router, a fresh start alone with `-Xint` (desktop `jbigi`): processor time at 60 s is 11.3 s without it and 8.0 s
with it (at 150 s: 11.8 and 8.6), so about 29% of start-up. One run each.

**In our program**, linked in (`JVM_PORT_LIBS=<libjbigi.a> scripts/dist.sh <out>`), ms each, second round:

| modulus, exponent (bits) | Java interpreted | Java, hot methods compiled | `jbigi` |
|---|---|---|---|
| 2048, 256 | 149 | 6.3 | 4.2 |
| 2048, 2048 | 1278 | 45.8 | 31.9 |
| 4096, 4096 | 8451 | 321 | 175 |

The whole router's first 90 s on the host in Node, two runs each on a busy machine: 33.7 and 29.2 s of processor time
without it, 33.2 and 31.2 s with it.

**Verdict**: `jbigi` is not linked in and `-Djbigi.enable=false` stays. With the compiler of hot methods it saves a third to
a half of a `modPow` and nothing that shows of a start. Without that compiler it would be 24 to 48 times faster than Java.
`examples/i2p/jbigi/build.sh` builds it (GMP, I2P's `jbigi.c`, `JNI_OnLoad_jbigi`); GMP's own `make check` passes on the
WASIX host (177 pass, 1 skipped, none fail). `make` does not see that `JVM_PORT_LIBS` changed: touch the library.

## Settings for a tab, and the frame

`examples/i2p/config/`, explained in `examples/i2p/README.md`. Not hidden mode: the router relays at most 50 tunnels
(10 minutes each, so a closed tab costs little) and is never floodfill. *Provisional*: a run on the public network would
say whether a tab should be hidden.

## In our Java

On `testnet.py`'s private network, Java with hot methods compiled, a machine that was also building:

| | WASIX host in Node (`host.sh`) | Built site in Chromium 159 (`tab/tab.mjs`) |
|---|---|---|
| Peers, tunnels and a page through the proxy (`proof.mjs`) | 51 s after start | 30, 37 and 53 s after start |

It asks each of its reseed hosts by name, which this machine does not resolve. From a server of this computer
(`i2p.reseedURL`) it took a signed `su3` (RSA 4096) over TLS: 6 routers of 6, tunnels built. The tunnel to the proxy did not
come within 400 s of such a first start, and not within 240 s on desktop Java from the same folder: the router's own way.

Some new routers get no client tunnel on that small network, on desktop Java too. Five new routers one after another on one
private network, 400 s each (`proof.mjs`): ours 4 of 5 (52 to 235 s), desktop Java 3 of 5 (73 to 229 s). With five more
each, nearly all on a network of their own, 8 of 10 and 8 of 10. A router that fails
logs the same on both: "No tunnels built after waiting 5 minutes", and tries again 20 s later.

An hour in the tab (`watch.mjs`), one page through the proxy at each row. Memory is all of the browser's (about 300 MB of it
Chromium's own) and of the stand-in for the network; processor time too. "Known" above 6 are the other test routers.

| min | known | active | exploratory | client | participating | memory MB | processor s | cores since | threads | page ms |
|---|---|---|---|---|---|---|---|---|---|---|
| 0 | 6 | 4 | 9 | 4 | 0 | 2026 | 39 | | 212 | 479 |
| 5 | 6 | 3 | 15 | 7 | 1 | 1843 | 56 | 0.06 | 213 | 881 |
| 10 | 8 | 6 | 11 | 6 | 3 | 1854 | 73 | 0.06 | 213 | 902 |
| 15 | 9 | 5 | 6 | 4 | 6 | 1828 | 88 | 0.05 | 212 | 843 |
| 20 | 9 | 6 | 7 | 4 | 9 | 1804 | 101 | 0.05 | 209 | 985 |
| 25 | 9 | 6 | 9 | 5 | 16 | 1798 | 113 | 0.04 | 209 | 614 |
| 30 | 9 | 7 | 6 | 4 | 15 | 1896 | 127 | 0.05 | 209 | 788 |
| 35 | 9 | 6 | 5 | 5 | 22 | 1898 | 141 | 0.05 | 210 | 427 |
| 40 | 9 | 6 | 7 | 4 | 20 | 1904 | 155 | 0.05 | 209 | 640 |
| 45 | 10 | 6 | 4 | 4 | 16 | 1815 | 169 | 0.05 | 215 | 714 |
| 50 | 11 | 7 | 4 | 7 | 20 | 1825 | 182 | 0.04 | 214 | 801 |
| 55 | 11 | 6 | 4 | 4 | 22 | 1819 | 196 | 0.05 | 214 | 564 |
| 60 | 12 | 6 | 6 | 5 | 21 | 1798 | 211 | 0.05 | 214 | 866 |

The tab's process alone holds 1.4 GB, 83 of its threads are Workers of the program (63 Java threads in the main group), and at rest
two thirds of the processor time is theirs, 0.03 of a core, spread thin: the busiest took 0.5 s of 100. The start is where the
time goes, about 30 s of it. Samples of its running threads: a quarter in reading and unpacking jars and defining classes,
a fifth in the console's thread (the two overlap), 12% in the filling of key pools. The public network's load was not seen.

### What a start costs

`start-cost.mjs` counts the processor time of everything below the command it starts, until the console answers, until a page comes through the
proxy, and a while after. The network was `testnet.py --routers 60 --floodfills 8 --known 240`: 300 descriptions to read and verify, most of
them of routers that take part in no tunnel, one in six of the others silent. Machine: 4 cores, 15 GB, Chromium 159, nothing else at work. Its speed
changed by up to a half from one hour to the next, so only numbers of one table, taken in turn, compare.

In a tab, means of three first starts (before: the host that made each waiting thread collect as an engine's last resort; now: `guest/rest.ts` of
the host, still every 10 s at most; the host as it is makes one a minute at most, which was not compared with the others in turn):

| Processor seconds | release candidate | before | now |
|---|---|---|---|
| until the console, 4 free cores | 20.8 | 23.7 | 20.1 |
| 40 s after it | 34.1 | 39.2 | 33.9 |
| second start over the same files: console, 40 s after | 20.1, 33.4 | 21.4, 37.4 | 19.6, 32.5 |
| half a core for all of it, two starts: console | 18.3 | 24.1 | 19.1 |
| the same: seconds of waiting for the console | 38 | 49 | 39 |
| memory 40 s after, MB | 1,776 | 1,348 | 1,427 |

A second start is no slower than a first one. The page through the proxy came 90 to 250 s after the start, on desktop Java too: tunnels are what it
waits for. One start each: 54 and 50 s of processor time used by then in a tab, 43 in Node, 7 on desktop Java.

Where a start goes, in the tab's own process, sampled 250 times a second (16.7 s until the console, where the system counted 16.5; 33 s in the five minutes after,
where it counted 34.6):

| Share | until the console | five minutes after |
|---|---|---|
| the engine on the program's threads: Workers made, modules read, linked, its collections | 24% | 25% |
| the engine's helpers: optimising `java.wasm` and made code, collecting | 22% | 30% |
| the system: starting threads, pages, futexes | 16% | 9% |
| JavaScript of the host: its calls, futexes | 10% | 11% |
| `java.wasm` loading classes, finding symbols | 8% | 1% |
| code compiled when first called | 6% | 2% |
| made code | 7% | 13% |
| the interpreter | 3% | 6% |
| our compiler; unpacking jars; the collector of Java | 1%; 1%; 0.3% | 0.4%; 0.1%; 0.2% |

No single thing is left to mend there: the largest is 80 threads, each a Worker. The compiler of hot methods costs the start little and pays within a
minute: 20 s until the console with it and 22 without, 33 and 56 s used 40 s later (`-XX:-UseWasmJIT`, taken in turn). Compiling a method after 1,000 calls in place
of 200 changes nothing that shows.

**The 162 s and 2,064 s once seen on the real network, on a busy server, were not seen again here with the release candidate**: not with 2,300 descriptions in the
database, a reseed over TLS from an empty one, hidden mode, half a core, twelve processors told to Java in Node, or the browser told that
memory is short. What a last-resort collection costs grows with how slow the computer is, but the release candidate makes none while one program runs.

### What a closed tab leaves

`reopen.mjs` ends the tab in the middle of a chosen change of its files, 30 times in a row, then lets it run: the same
identity and the same 6 routers after each, no error in its logs, console answering. After the hour above: closed, opened, 12
known routers, tunnels and the page again. What it took:

- **`router.info` is written in place, 1 to 64 bytes at a time**, about 0.1 s in a tab. Cut there, the router finds the file
  damaged, deletes its keys with it and is a stranger to the network. `Start.java` removes the file before each start: the
  router makes it anew from its keys. Before it, the keys were other ones or gone after 7 of 12 such closings.
- **Mapped files**: the console's graphs (`rrd/`) are lost by a tab that goes, and unreadable after. They are kept in memory
  (`routerconsole.graphPersistent=false`).
- **`router.ping`** says a router runs; a tab opened again within a minute waited a minute for it to age. It is in memory now
  (`router.pingFile`), and the plugin's `"single": true` lets one tab of the site run.
- **Temporary folders** of each start stayed for ever: `-Di2p.dir.temp=/dev/shm`.

### What a browser has to give

`net.localAddresses()`: a computer whose network cards Java cannot list is offline to the router, which then waits (seen in
Node). Orivon answers none where the person uses a proxy or a tunnel. What was seen in Orivon, on a new private network each time:

- **The person's own proxy as the site's tunnel** (SOCKS5, with UDP): the console shows, and the router says "Testing" and
  links to 1 peer, by the proxy, but had no client tunnel after 300 s in one run, so no `.i2p` page. The same settings without
  the tunnel, right after: 3 peers, tunnels and the page. Nobody can reach the router there: it listens on loopback only.
- **A proxy the system names**: the browser refuses each socket, the console's on 7657 among them. The page stays on "Waiting for
  the program to serve on port 7657..." and says nothing of a proxy; only the page's developer console has a line.

## In the Orivon browser

The site of `examples/i2p` as `orivon-sdk build` makes it (450 files, 86 MB), opened headless at `127.0.0.1` and allowed on the
browser's own question; Linux x86_64, a machine that was also building. The private network is `wire.sh` with `testnet.py`:
"any computer on the internet" does not cover 127.0.0.1 nor home addresses, so the network has addresses of its own, and each
router one in another /16, since I2P takes no two of one /16 into a tunnel.

The console showed in the page's frame within 20 s of the yes; peers, tunnels and a page through the proxy (`proof.mjs`) in under 115 s. The console's
links, its session and a form (the bandwidth limits) work in the frame. A closed tab opened again served after 14.5 s with the same
keys, asked nothing and passed `proof.mjs`. A second tab says that the program already runs; after "Close" on the question the page says that Java was not started.

| min after the yes | tab's processor s | tab's memory, MB (RSS) | threads | whole browser: processor s, memory MB (PSS) |
|---|---|---|---|---|
| 1 | 19 | 1303 | 88 | 27, 1710 |
| 5 | 42 | 1359 | 99 | 64, 1672 |
| 20 | 65 | 1382 | 93 | 97, 1692 |

Plain Chromium above, with its stand-in counted in: 39 s at the start, 56 s after 5 min, 101 s after 20; 1.4 GB in the tab's process, 1.8 GB in all.
Between minutes 2 and 5 other work on the machine (load 23 to 37) and the console pages looked at then are in the number.
