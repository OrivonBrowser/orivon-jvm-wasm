#!/usr/bin/env python3
"""Writes docs-table.json beside this file from what tests/run.sh printed, so that the page's table is never typed by hand.

  tests/run.sh <areas...> > run.log
  python3 -I notes/docs/docs-table.py --host <version of the host used> --build <version of this program> run.log [...]

The log of tests/jtreg/run.py is read the same way: its areas are OpenJDK's own tests. The table between the two
`docs-table` comments of java.mdx is written from the same numbers. A later log replaces the areas it names. An area that has no line in any log is not in the table.
With --add the areas of docs-table.json stay but for those the logs name, and an area measured with another build or host than the table's says so.
"""
import argparse
import json
import re
from pathlib import Path

LINE = re.compile(r'^([a-z0-9_/.-]+): (\d+)/(\d+) passed(?:, (\d+) skipped)?(?:, differ as known: (.*?))?(?:, FAILED: (.*?))?(?: \(\d+s\))?$')
NAMES = {'busy': 'Whatever is asked beside threads that compute', 'jit': 'The compiler of hot methods', 'crypto': 'Cryptography', 'files': 'Files', 'gc': 'Memory and collection', 'http': 'HTTP and HTTP/2', 'jars': 'Libraries, as jars',
         'lang': 'Language', 'natives': 'Mapped files, java.lang.foreign, agents', 'net': 'TCP, UDP, multicast', 'nio': 'NIO',
         'process': 'Other processes', 'signals': 'Signals and exit', 'text': 'Text, locales, time', 'threads': 'Threads',
         'tls': 'TLS', 'images': 'Pictures read and written', 'jni': 'Libraries in C and C++ (JNI, JNA)', 'jnisig': 'Every kind of native signature',
         'ffm': '`java.lang.foreign`: structures, unions, calls', 'load': 'A program under load', 'serve': 'A server', 'order': 'The order of memory between threads',
         'awt': 'AWT without a window', 'swing': 'Swing', 'javafx': 'JavaFX', 'debugger': 'A debugger'}

p = argparse.ArgumentParser()
p.add_argument('--host', required=True)
p.add_argument('--build', required=True)
p.add_argument('--add', action='store_true')
p.add_argument('logs', nargs='+')
args = p.parse_args()

areas = {}
for log in args.logs:
    for line in Path(log).read_text(errors='replace').splitlines():
        m = LINE.match(line)
        if m:
            area, ok, total, skipped, known, failed = m.groups()
            areas[area] = {'area': area, 'programs': int(total), 'passed': int(ok), 'skipped': int(skipped or 0),
                           'failed': f'{failed or ""} {known or ""}'.split()}
if not areas:
    raise SystemExit('docs-table.py: no area line in ' + ' '.join(args.logs))

here = Path(__file__)
build, host = args.build, args.host
if args.add:
    kept = json.loads(here.with_name('docs-table.json').read_text())
    build, host = kept['build'], kept['host']
    if (build, host) != (args.build, args.host):
        for a in areas.values():
            a.update(build=args.build, host=args.host)
    areas = {a['area']: a for a in kept['areas']} | areas
table = {'build': build, 'host': host, 'areas': [areas[a] for a in sorted(areas)]}
table['programs'] = sum(a['programs'] for a in table['areas'])
table['passed'] = sum(a['passed'] for a in table['areas'])
here.with_name('docs-table.json').write_text(json.dumps(table, indent=2) + '\n')

rows = ['| Area | Programs | Pass |', '|---|---|---|']
for a in table['areas']:
    name = f"OpenJDK's own tests, `{a['area']}`" if '/' in a['area'] else NAMES.get(a['area'], a['area'])
    rows.append(f"| {name} | {a['programs']} | {a['passed']} |")
rows.append(f"| **All** | **{table['programs']}** | **{table['passed']}** |")
page = here.with_name('java.mdx')
text, n = re.subn(r'(\{/\* docs-table \*/\}\n).*?(\{/\* /docs-table \*/\})', lambda m: m[1] + '\n'.join(rows) + '\n' + m[2], page.read_text(), flags=re.S)
if n != 1:
    raise SystemExit('docs-table.py: java.mdx has no docs-table comments')
page.write_text(text)
print(f"docs-table.json: {table['passed']}/{table['programs']} programs, {len(table['areas'])} areas")
