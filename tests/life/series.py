# series.py <jsonl>...: minute, the tab's memory (MB), threads, the browser's memory, and what the program said, every tenth minute and the last.
import json, sys
for path in sys.argv[1:]:
    lines = [json.loads(l) for l in open(path)]
    print('==', path.rsplit('/', 1)[-1])
    mins = [l for l in lines if l['name'].startswith('minute')]
    for i, l in enumerate(mins):
        if i % 10 == 9 or i in (0, len(mins) - 1): print(l['name'], 'tab', l.get('tab'), 'threads', l.get('threads'), 'browser', l.get('browser'), '|', l.get('said', '').split(' // ')[-1][:260])
    for l in lines:
        if not l['name'].startswith('minute'): print(l['name'], 'ok' if l['ok'] else 'FAIL', l.get('code'), (l.get('err') or '')[:200])
