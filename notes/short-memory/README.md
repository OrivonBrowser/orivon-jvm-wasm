# Measuring on a computer short of memory

Linux tools for what a program costs where memory is short and counted as Windows counts it.

| File | What it does |
|---|---|
| `commit.cc` | A preload that counts every writable private page as used, touched or not, and refuses more than `COMMIT_LIMIT_MB` |
| `low.sh` | Runs a command in the cgroups `rw`: 2.5 GB of memory (set by hand), swap, a share of the processor |
| `run.py` | One run of Java on a given checkout of the host: time, processor time, the most committed, swap |
| `steady.py` | What an idle program with many threads holds, by kind |
| `gc.mjs`, `gc.sh` | What makes an engine collect in a thread that never returns to its event loop, and whether it drops compiled code |

The paths in them are those of one cloud machine.
