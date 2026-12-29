#!/usr/bin/env python3
"""report.py <results.jsonl>...: one row a program of what all.sh wrote: the answer, seconds and MB of each engine, and the two ratios."""
import json, sys
rows = {}
for file in sys.argv[1:]:
    for line in open(file):
        r = json.loads(line)
        r['answer'] = 'ok' if r['answer'] == 'recorded' else r['answer']
        rows.setdefault(r['app'], {})['tab' if r['tab'] else r['engine']] = r
ENGINES = ('desktop', 'jit', 'int', 'tab')
print('| program |' + ''.join(f' {e} |' for e in ENGINES) + ' jit/desktop | int/jit | tab/jit |')
print('|---|' + '---|' * 7)
for name, got in sorted(rows.items()):
    cells = [f"{got[e]['answer']} {got[e]['s']}s {got[e]['mb']}MB" if e in got else '-' for e in ENGINES]
    def ratio(a, b):
        return f"{got[a]['s'] / max(got[b]['s'], 0.1):.1f}" if a in got and b in got and got[a]['answer'] == got[b]['answer'] != 'FAIL' else '-'
    print(f'| {name} | ' + ' | '.join(cells) + f" | {ratio('jit', 'desktop')} | {ratio('int', 'jit')} | {ratio('tab', 'jit')} |")
