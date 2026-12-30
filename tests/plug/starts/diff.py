# diff.py <answers of oracle.mjs> <PLUG_OUT of probe.test.ts> <folder oracle.mjs ran in>: the ways to start Java that answer otherwise in a tab than in Node.
import json, re, sys
expected = json.loads(open(sys.argv[1]).read().split('@@RESULTS@@')[-1])
ours = json.load(open(sys.argv[2]))['results']
def norm(v):
    s = json.dumps(v, sort_keys=True, ensure_ascii=False).replace(sys.argv[3].rstrip('/'), '/orivon/app')
    s = re.sub(r'OpenJDK (Runtime|64-Bit|Zero)[^\\]*', 'OpenJDK VM', s)
    return re.sub(r'Temurin[^\\]*', '', s)
same = 0
for name, answer in ours.items():
    if name in expected and norm(expected[name]) == norm(answer): same += 1; continue
    print('##', name); print('  desktop', norm(expected.get(name))[:260]); print('  ours   ', norm(answer)[:330])
print('same', same, 'of', len(ours))
