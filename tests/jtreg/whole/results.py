#!/usr/bin/env python3
"""results.py <suite> <work folder> <file of the tests asked for> [<work folder of desktop Java> [<that of ours with nothing compiled>]]: one line for each test, tab separated:
suite, test, result, seconds, reason, and for one that failed its result with nothing compiled. The results: pass, fail, error, timeout; `left out`: its @requires or a list says no;
`desktop`: desktop Java does not pass it either, on this machine, so it is no answer."""
import re, sys
from pathlib import Path


def read(work):
    found = {}
    for f in Path(work).rglob('*.jtr'):
        text = f.read_text(errors='replace')
        head = text.split('#section:', 1)[0]
        get = lambda k: (m := re.search(r'^%s=(.*(?:\\\n.*)*)$' % k, head, re.M)) and re.sub(r'\\(.)', r'\1', m[1])
        # `test` names the file; a file with several tests is named by the .jtr, as A_id1.jtr is A.java#id1.
        name = get('test') or str(f.relative_to(work))
        m = re.search(r'^id=(.*)$', head, re.M)
        if m and '#' not in name:
            name += '#' + m[1]
        status = get('execStatus') or 'Error. no status'
        kind, _, why = status.partition('. ')
        kind = {'Passed': 'pass', 'Failed': 'fail', 'Error': 'error'}.get(kind, kind.lower() or 'error')
        if kind == 'pass' and 'jtreg.SkippedException' in why + text:
            kind, why = 'left out', 'the test skips itself: ' + ((re.search(r'jtreg\.SkippedException: (.*)', text) or [0, ''])[1])
        if 'nativepath' in why:
            kind, why = 'left out', 'needs a library in C (whole/natives.sh)'
        if kind in ('fail', 'error') and re.search(r'timed? ?out|Timeout', why, re.I):
            kind = 'timeout'
        if kind == 'fail' and 'threw exception' not in why:
            why += ' | ' + first(text)
        found[name] = (kind, int((get('elapsed') or '0').split()[0]) // 1000, ' '.join(why.split())[:300])
    return found


def first(text):
    """The first line of what a failed test wrote that says why."""
    last = text.rsplit('#section:', 1)[-1]
    if '#section:' in text and 'result: Passed' in last:
        last = text
    for pattern in (r'^.*(?:SIG[A-Z]+ \(0x|Internal Error|RuntimeError|LinkError|CompileError).*$', r'^Error: .*$', r'^Unrecognized VM option.*$', r'^(?:Caused by: |Exception in thread .*? )?[\w.$]+(?:Exception|Error|Failure)\b.*$', r'^.*(?:FAILED|failed|error).*$'):
        m = re.search(pattern, last, re.M)
        if m:
            return m[0]
    return ''


def main():
    suite, work, asked = sys.argv[1:4]
    ours, desktop = read(work), read(sys.argv[4]) if len(sys.argv) > 4 else {}
    interpreted = read(sys.argv[5]) if len(sys.argv) > 5 else {}
    for t in Path(asked).read_text().split():
        kind, seconds, why = ours.get(t, ('left out', 0, 'not selected: @requires, @key or left-out.txt'))
        if kind in ('fail', 'error', 'timeout') and t in desktop and desktop[t][0] != 'pass':
            why = f'desktop {desktop[t][0]}: {desktop[t][2]} | ours {kind}: {why}'[:300]
            kind = 'desktop'
        print(suite, t, kind, seconds, why.replace('\t', ' '), *(['interpreted: ' + interpreted[t][0]] if t in interpreted and kind != 'desktop' else []), sep='\t')


if __name__ == '__main__':
    main()
