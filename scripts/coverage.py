#!/usr/bin/env python3
"""coverage.py <export.json of llvm-cov> <patches/openjdk> <out folder> [--quiet]: what nothing reached, for scripts/coverage.sh report.
Of the compiler's own sources and stack_zero.cpp everything counts, of other files the lines our patches add.
Writes <out>/unreached.txt, and <out>/reached.json, by which scripts/mutate.py leaves out what no test gets to."""
import json, re, sys
from collections import defaultdict
from pathlib import Path

export, patches, out = json.load(open(sys.argv[1])), Path(sys.argv[2]), Path(sys.argv[3])
OWN = {'wasmJit.cpp', 'wasmJitHost.cpp', 'wasmJit.hpp', 'stack_zero.cpp', 'stack_zero.hpp'}

added = defaultdict(set)
for p in sorted(patches.glob('*.patch')):
    name = None
    for l in p.read_text().splitlines():
        if l.startswith('+++ '): name = l[6:].split('\t')[0]
        elif l.startswith('+') and name and len(l.strip('+ \t;{}()')) > 2: added[name].add(' '.join(l[1:].split()))

report, reached, total = [], {}, defaultdict(int)
for f in sorted(export['data'][0]['files'], key=lambda f: Path(f['filename']).name):
    path = Path(f['filename']); name = path.name
    ours = next((a for a in added if str(path).endswith('/' + a)), None)
    if name not in OWN and ours is None: continue
    text = path.read_text().splitlines()
    of_interest = lambda n: name in OWN or (n <= len(text) and ' '.join(text[n - 1].split()) in added[ours])
    # A line's count: the largest of the regions that begin on it, or of the one that goes on over it.
    counts, open_count, segments = {}, None, defaultdict(list)
    for s in f['segments']: segments[s[0]].append(s)
    for n in range(1, len(text) + 1):
        here = [s for s in segments[n] if s[3] and s[4] and not s[5]]
        c = [s[2] for s in here] + ([open_count] if open_count is not None and not (segments[n] and segments[n][0][1] == 1) else [])
        if c and text[n - 1].strip(' {}();'): counts[n] = max(c)
        for s in segments[n]: open_count = s[2] if s[3] else None
    lines = [n for n in counts if of_interest(n)]; missing = [n for n in lines if counts[n] == 0]
    branches = defaultdict(lambda: [0, 0])
    for b in f['branches']:
        if of_interest(b[0]): k = (b[0], b[1], b[2], b[3]); branches[k][0] += b[4]; branches[k][1] += b[5]
    if not lines: continue
    sides = 2 * len(branches); cold = [(k, t) for k, (yes, no) in sorted(branches.items()) for t, c in ((True, yes), (False, no)) if c == 0]
    total['lines'] += len(lines); total['missing'] += len(missing); total['sides'] += sides; total['cold'] += len(cold)
    report.append(f'== {name}: {len(lines) - len(missing)} of {len(lines)} lines, {sides - len(cold)} of {sides} sides of branches')
    gone = set(missing)
    for n in missing: report.append(f'{name}:{n}: never: {text[n - 1].strip()[:150]}')
    for (a, b, c, d), side in cold:
        if a in gone: continue
        what = text[a - 1][b - 1:d - 1] if a == c else text[a - 1][b - 1:] + ' ...'
        report.append(f'{name}:{a}:{b}: never {"true" if side else "false"}: {what[:150]}')
    reached['port/jit/' + name if 'wasmJit' in name else 'jvm:src/hotspot/cpu/zero/' + name] = sorted(n for n in counts if counts[n] > 0)

functions = defaultdict(int)
for fn in export['data'][0]['functions']:
    if any(Path(x).name in OWN for x in fn['filenames'][:1]): functions[fn['name'].split(':')[-1]] += fn['count']
never = sorted(n for n, c in functions.items() if c == 0)
head = [f'{total["lines"] - total["missing"]} of {total["lines"]} lines reached, {total["sides"] - total["cold"]} of {total["sides"]} sides of branches, {len(functions) - len(never)} of {len(functions)} functions',
        'functions never called: ' + (' '.join(never) or 'none')]
(out / 'unreached.txt').write_text('\n'.join(head + report) + '\n'); (out / 'reached.json').write_text(json.dumps(reached))
print('\n'.join(head + ([l for l in report if l.startswith('==')] if '--quiet' in sys.argv else report)))
