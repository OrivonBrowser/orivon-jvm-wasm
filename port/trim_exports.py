#!/usr/bin/env python3
"""Leaves in a program that loads libraries only the exports they may use.

The linker exports all of a pic program: 34,000 names, most of them HotSpot's.
The host copies a record of each to every thread, so that one took 150 ms and
20 MB to start. And a library's inline function of the same name as one of
HotSpot's (a class Node or Thread) would be bound to that one.

What stays: the C library's names, those of JNI, what the program itself or the
host's loader asks for by name, and exports that are no function and no number.

A library's dlopen and dlsym are the program's orivon_library_dlopen and
orivon_library_dlsym (gen_dlfcn.py), under the names it asks for.

usage: trim_exports.py program.wasm libc.a [more.a ...]
"""

import os
import re
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_dlfcn import archive_members, leb, name_at, parse_object

KEPT = re.compile(r"^(__|_start$|_initialize$|wasi_|JNI_|JVM_|JAWT_|asyncify_|orivon_)")
OF_LIBRARIES = "orivon_library_"
IMPORT, EXPORT = 2, 7
FUNCTION, GLOBAL = 0, 3


def number(value):
    out = bytearray()
    while True:
        out.append((value & 0x7F) | (0x80 if value > 0x7F else 0))
        value >>= 7
        if not value:
            return bytes(out)


def limits(buf, pos):
    flags, pos = leb(buf, pos)
    _, pos = leb(buf, pos)
    if flags & 1:
        _, pos = leb(buf, pos)
    return pos


def asked_for(buf, pos):
    """The names the program imports from itself through the loader's tables."""
    names = set()
    count, pos = leb(buf, pos)
    for _ in range(count):
        module, pos = name_at(buf, pos)
        name, pos = name_at(buf, pos)
        kind = buf[pos]
        pos += 1
        if kind == 0:
            _, pos = leb(buf, pos)
        elif kind == 1:
            pos = limits(buf, pos + 1)
        elif kind == 2:
            pos = limits(buf, pos)
        elif kind == 3:
            pos += 2
        else:
            _, pos = leb(buf, pos + 1)
        if module.startswith("GOT.") or module == "env":
            names.add(name)
    return names


def main():
    program, archives = sys.argv[1], sys.argv[2:]
    libc = {name for a in archives for member, _ in archive_members(a) for name, _, _ in parse_object(member)}
    if "malloc" not in libc:
        sys.exit("trim_exports.py: no malloc in %s: is that the C library?" % " ".join(archives))
    buf = open(program, "rb").read()
    out, wanted, pos = [buf[:8]], set(), 8
    while pos < len(buf):
        start, section = pos, buf[pos]
        size, pos = leb(buf, pos + 1)
        end = pos + size
        if section == IMPORT:
            wanted = asked_for(buf, pos)
        if section != EXPORT:
            out.append(buf[start:end])
            pos = end
            continue
        count, pos = leb(buf, pos)
        kept, others = [], {}
        for _ in range(count):
            first = pos
            name, pos = name_at(buf, pos)
            what = pos
            kind = buf[pos]
            _, pos = leb(buf, pos + 1)
            if name.startswith(OF_LIBRARIES):
                others[name[len(OF_LIBRARIES):]] = buf[what:pos]
            elif kind not in (FUNCTION, GLOBAL) or name in libc or name in wanted or KEPT.match(name):
                kept.append((name, buf[first:what], buf[what:pos]))
        missing = {"dlopen", "dlsym"} - others.keys() | others.keys() - {name for name, _, _ in kept}
        if missing:
            sys.exit("trim_exports.py: %s is not exported under both its names" % ", ".join(sorted(missing)))
        kept = [name_part + others.get(name, what) for name, name_part, what in kept]
        body = number(len(kept)) + b"".join(kept)
        out.append(bytes([EXPORT]) + number(len(body)) + body)
        print("trim_exports.py: %d exports of %d" % (len(kept), count))
    # Written beside and renamed: nobody reads half of it.
    with open(program + ".writing", "wb") as f:
        f.write(b"".join(out))
    os.chmod(program + ".writing", os.stat(program).st_mode)
    os.replace(program + ".writing", program)


if __name__ == "__main__":
    main()
