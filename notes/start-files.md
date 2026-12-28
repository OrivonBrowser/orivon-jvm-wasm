# What a large Java program reads and writes while it starts

The I2P router (`examples/i2p`) in headless Chromium (`tab/tab.mjs`) and in Node, on `testnet.py`'s private network, with a database
of 300 or 3,000 other routers (`--known 3000 --join`, the rest removed for 300), on a build machine of 4 cores that was also building.
Counted in the kernel by call, path and thread. "Before" is the host of an earlier change; "after" has the changes below. The public network was not reached.

## A start in the tab, 300 routers, second start over its own files

| | before | after |
|---|---|---|
| File calls that wait for the kernel's thread | 19,000 | 7,700 |
| of them reads and seeks of the site's jars and `lib/modules` | 11,300 | 64 |
| Calls that leave the kernel's Worker for the page's store, and their time added up | 4,050, 13.7 s | 3,230, 5.8 s |
| Listings of the folder of links | 195 | 38 |

"Before" was counted with the old `tab.mjs`, which gives no kinds with a listing (below), so part of the fall in calls to the store is the stand-in's.

- **What waits**: `JobQueue` for the database (for each router's file a look, an open, a stat, a read, a close, one after the other; 1 to 3 ms each in a
  quiet tab, 5 to 90 in a busy one), the console's thread for jars and `lib/modules`, `main` for `lib/modules`. At most 6 file calls were under way at once, and 3 of 4 were alone.
- In Node the same calls take 0.02 to 0.4 ms each and 1.7 s in all.
- The console did not wait for the database: with 3,000 routers it came as soon as with 300. 5,000 of the 7,700 calls left are the router reading its small
  certificates a byte at a time; they are under the 32 KiB from which a thread reads a shipped file by itself.

## What was done

| Where | What |
|---|---|
| Host | Threads read shipped files of 32 KiB and more from shared memory, with no call |
| Host | Small writes that follow each other go to the store together, in order, before anybody could notice that the program went on |
| Host | A file opened to read and write is held in blocks with the program's own writes in them |
| Host | The first 16 KiB of a file come with its open; a file only read is closed behind the program; the store of links is asked once for each empty file; the next names of a listing are looked at early |
| Plugin | The folders of shipped files are made side by side, not one after the other |
| `tab.mjs` | Answers `readdir` with kinds, `rmdir`, `utimes` and `chmod`, as the browser does; without them each listing cost a look at every name |

## Until the console answers

Seconds after the start, and processor seconds of the browser with the stand-in; three runs each, one after the other, both with the new `tab.mjs`:

| | first start | second start |
|---|---|---|
| before | 12.8, 12.2, 11.5 (22.0, 22.3, 23.4) | 13.0, 12.5, 11.1 (22.4, 22.9, 22.7) |
| after | 7.9, 11.6, 9.2 (18.6, 21.4, 19.9) | 9.9, 9.7, 9.1 (18.8, 20.9, 20.0) |

The gain is that of the threads' own reads. The other changes of the host alone, measured on a busier machine (load 5 to 25), gave none: first start 14.5, 19.2, 24.1
against 13.1, 17.2, 18.6 before, second 16.0, 26.7, 30.6 against 15.1, 21.1, 14.0.

## The hosts database

`hostsdb.blockfile` is made when the first client tunnel wants a name: 10,692 reads, 3,506 seeks and 8,848 writes, nearly all of one byte. Alone, in Node with
2 ms added to each call to the store: 38.1 s before, 6.9 s after. Opening it again: 2.8 to 3.4 s before and after. On desktop Java 1.2 s and 0.8 s.

"Not closed cleanly" is a mark in the file, set while it is open: a router killed on Linux finds it too. Killed 0.1 to 1.8 s into making it, six times each,
desktop Java and ours came back alike: a file cut before its first page was whole is thrown away and made again, a later one is opened as it is.
Since writes reach the disk in the order they were made, a closed tab leaves what a program killed up to 5 ms earlier would have left.
