#!/usr/bin/env python3
"""verdict.py <file>.tsv...: what all.sh wrote, each failure with its cause, from the words the test left (<file>.failed.tar.zst beside it).

Prints the lines for left-out*.txt of those that no run of ours can answer, a reason above each group, and then `OPEN` lines: those to look into.
A cause is only what the test itself says when it gives up, never a guess from its name. Read a new group once before it goes into a list."""
import re, subprocess, sys
from collections import defaultdict
from pathlib import Path

CAUSES = [
    ("Starts jcmd or a tool like it, which a site does not have (notes/docs/java.mdx).", r"Failed to find (?:jcmd|jstack|jps|jstat|jinfo|jmap)\b|Could not find file \S+/bin/\w+"),
    ("Asks whether, or by which of HotSpot's compilers, a method was compiled.",
     r"is not compiled: expected true|expected compilation \(level\)|Should be compiled now|(?:must|should|expected to|has to) be (?:osr |c[12][- ])?compiled|not compiled at|Couldn't compile|"
     r"[Cc]ompilation (?:was )?(?:expected|failed to)|can not be run in interpreter|is not compilable|not enqueued|No compiler|Method .* was not (?:osr )?compiled|not been compiled|didn't get compiled|should be compilable|should still be compiled|unknown VM: OpenJDK Zero VM|TESTBUG: .*compil"),
    ("Reads what HotSpot's compilers print, or sets how many threads they have.",
     r"CICompilerCount \(\d+\) cannot be|Arena usage \S+ missing|'c[12]\.\*Arena usage|'BranchData' missing|'Test_C[12]/|' HugeSwitch::shortMethod|'intx CompileThreshold = "),
    ("Is about the parts of the cache of HotSpot's compiled code, which ours does not have.", r"has no meaningful effect with -Xint|fillCodeCacheSegment"),
    ("Wants pages of memory that nobody may touch, which WebAssembly does not have.", r"'stack guard pages' missing"),
    ("Changes a field marked @Stable and wants the old value: HotSpot's compilers fold it, ours reads it.", r"(?m)^compiler\.stable\.\S+: FAILED"),
]


def texts(tsv):
    """The .jtr of each failure, by name."""
    tar = tsv.with_suffix('').with_suffix('.failed.tar.zst') if tsv.suffix == '.tsv' else None
    if not tar or not tar.exists():
        return {}
    import io, tarfile
    raw = subprocess.run(['zstd', '-dc', str(tar)], capture_output=True).stdout
    out = {}
    try:
        with tarfile.open(fileobj=io.BytesIO(raw)) as t:
            for m in t:
                if m.isfile():
                    out[m.name.removeprefix('./')] = t.extractfile(m).read().decode(errors='replace')
    except tarfile.TarError as e:
        print(f'# {tar}: {e}', file=sys.stderr)
    return out


def main():
    groups, still = defaultdict(list), []
    for name in sys.argv[1:]:
        left = texts(Path(name))
        for line in Path(name).read_text().splitlines():
            suite, test, kind, seconds, why, *more = line.split('\t')
            if kind not in ('fail', 'error', 'timeout'):
                continue
            file = re.sub(r'\.[a-z]+#(.*)$', r'_\1.jtr', test) if '#' in test else re.sub(r'\.[a-z]+$', '.jtr', test)
            text = left.get(file, '') + why
            cause = None if kind == 'timeout' else next((c for c, pattern in CAUSES if re.search(pattern, text)), None)
            if cause:
                groups[cause].append(test)
            else:
                still.append((test, kind, seconds, why[:230], *more))
    for cause, tests in groups.items():
        print('# ' + cause)
        for t in sorted(set(tests)):
            print(t, '0 generic-all')
    for s in still:
        print('OPEN', *s, sep='\t')


if __name__ == '__main__':
    main()
