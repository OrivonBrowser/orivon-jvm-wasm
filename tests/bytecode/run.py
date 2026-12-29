#!/usr/bin/env python3
"""Every bytecode, as class files that Gen.java writes, on ours in many ways; desktop Java's interpreter says what is right.

  run.py [--ways off,eager,...] [--seeds 1-300] [--families arith,flow,...] [--shard k/n] [--batch 300] [--out <folder>]

What is compared of each case (rt/Sink.java): every result to the bit, or the exception's class, message, causes and stack trace with its
lines, and what the case changed before. The variables are those of ../run.sh (DESKTOP_JAVA, JAVA_WASM, JAVA_HOME_IMAGE, SHIM), LAUNCH_TAB=1
runs it in a tab, JOBS (3) processes run at once. One line for each case that differs, `DIFF <way> <case> <mode> ...`, or that ends the
program (`CRASH`, `HANG`), with the answers in words; then for each way a line `WAY ...` with the counts and how many of the methods were
compiled. Exit 0: all the same.
"""
import argparse, concurrent.futures as futures, itertools, os, re, shutil, subprocess, sys, threading, time
from pathlib import Path

HERE = Path(__file__).resolve().parent
DESKTOP = os.environ.get('DESKTOP_JAVA') or sys.exit('DESKTOP_JAVA: the folder of a desktop JDK 27')
JOBS = int(os.environ.get('JOBS', '3'))
CLEAN = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS')}
C, L = '-XX:WasmJITCallThreshold=', '-XX:WasmJITLoopThreshold='
NEVER = '1000000000'
# way: options of the virtual machine, what Run is told
WAYS = {
    'off': (['-XX:-UseWasmJIT'], ['reps=3']),                                          # the interpreter alone
    'eager': ([C + '1', L + '1'], ['reps=4']),                                         # compiled at the first call, when nothing is resolved
    'osr': ([C + NEVER, L + '1'], ['reps=3', 'modes=l', 'n=6']),                       # only entered in the middle of a loop
    'late': ([C + '20', L + '60'], ['reps=6', 'calls=70', 'n=12']),                            # called until hot; copied into the caller where it fits
    'noinline': ([C + '20', L + '60', '-XX:-WasmJITInline'], ['reps=6', 'calls=70', 'n=12']),  # the same, never copied
    'hot': ([], ['reps=4', 'calls=260', 'n=300']),                                     # as it is shipped
    'gc': ([C + '5', L + '5', '-Xmn1m', '-XX:TLABSize=2k', '-XX:MinTLABSize=1k', '-XX:-ResizeTLAB'], ['reps=4', 'calls=30', 'gc=1']),
    'again': ([C + '1', L + '1', '-XX:WasmJITRecompileExits=1'], ['reps=6', 'calls=12']),  # compiled anew as soon as code met something unresolved
    'threads': ([C + '20', L + '60'], ['reps=6', 'calls=40', 'threads=8']),
}
# Faults that are written down and not mended: `<fault> <what of the cases, a regular expression>`. They stay red, and are only counted.
KNOWN = [(l.split(' ', 1)[0], re.compile(l.split(' ', 1)[1])) for l in (HERE / 'known.txt').read_text().splitlines() if l and l[0] != '#']
MODE = {'b': 'body', 'c': 'caller', 'l': 'loop'}


def build(out, seeds, families):
    env = dict(CLEAN)
    for d in ('gen', 'rt'):
        (out / d).mkdir(parents=True, exist_ok=True)
    javac = [DESKTOP + '/bin/javac', '-nowarn', '-encoding', 'UTF-8']
    subprocess.run(javac + ['-d', str(out / 'rt'), *map(str, sorted((HERE / 'rt').glob('*.java')))], check=True, env=env)
    subprocess.run(javac + ['-d', str(out / 'gen'), *map(str, sorted(HERE.glob('*.java')))], check=True, env=env)
    print(subprocess.run([DESKTOP + '/bin/java', f'-Drt={out}/rt', '-cp', str(out / 'gen'), 'Gen', str(out / 'cases'), *seeds, *families], check=True, env=env, capture_output=True, text=True).stdout.strip(), flush=True)


class Runner:
    def __init__(self, out):
        self.out, self.count, self.lock = out, itertools.count(), threading.Lock()

    def start(self, cases, vm, told, desktop, seconds):
        """One start of Java. Gives (answers by (case, mode), the output, the status)."""
        root = self.out / f'run{next(self.count)}'
        for d in ('app', 'work', 'tmp', 'home'):
            (root / d).mkdir(parents=True)
        shutil.copytree(self.out / 'rt', root / 'app/rt')
        os.link(self.out / 'cases/cases.zip', root / 'app/cases.zip')
        (root / 'app/list').write_text(''.join(' '.join(c[:3]) + '\n' for c in cases))
        env = dict(CLEAN)
        if desktop:
            env['LAUNCH_JAVA'] = DESKTOP + '/bin/java -Xint -XX:+UseSerialGC -Xmx512m -Xss1m'
        vm = ['-XX:-OmitStackTraceInFastThrow'] + ([] if desktop else ['-XX:+PrintWasmJIT']) + vm
        with open(root / 'out', 'wb') as o, open(root / 'err', 'wb') as e:
            r = subprocess.run(['bash', str(HERE.parent / 'launch.sh'), str(root), str(seconds), *vm, '-cp', '@APP@/rt', 'rt.Run', '@APP@/cases.zip', '@APP@/list', *told], stdout=o, stderr=e, env=env)
        text = (root / 'out').read_text(errors='replace')
        err = (root / 'err').read_text(errors='replace')
        if not desktop and r.returncode not in (0, 124, 137):
            # Whole: a crash may not come again.
            kept = self.out / f'crash-{root.name}'
            kept.mkdir()
            for f in ('out', 'err', 'app/list'):
                shutil.copy(root / f, kept)
            for f in (root / 'work').glob('hs_err*'):
                shutil.copy(f, kept)
        shutil.rmtree(root)
        answers = {}
        for m in re.finditer(r'^=(\w+) ([bcl]) (.*)$', text, re.M):
            answers[m[1], m[2]] = m[3]
        return answers, text, err, r.returncode


def words(text):
    """The answers in words, by run and vector."""
    d, run = {}, ''
    for l in text.split('\n'):
        if l.startswith(' run '):
            run = l
        m = re.match(r'  #(\d+) (.*)', l)
        if m:
            d.setdefault((run, int(m[1]), sum(1 for k in d if k[:2] == (run, int(m[1])))), m[2])
    return d


def main():
    p = argparse.ArgumentParser()
    p.add_argument('--ways', default=','.join(WAYS)); p.add_argument('--seeds', default='1-300'); p.add_argument('--families', default='')
    p.add_argument('--shard', default='1/1'); p.add_argument('--batch', type=int, default=300); p.add_argument('--out', default=(os.environ.get('TMPDIR') or '/tmp') + '/bytecode-' + str(os.getpid()))
    p.add_argument('--seconds', type=int, default=900); p.add_argument('--show', type=int, default=40)
    a = p.parse_args()
    out = Path(a.out).resolve()
    out.mkdir(parents=True, exist_ok=True)
    build(out, a.seeds.split('-'), [f for f in a.families.split(',') if f])
    k, n = map(int, a.shard.split('/'))
    cases = [l.split(' ', 4) for l in (out / 'cases/cases.txt').read_text().splitlines()]
    cases = cases[k - 1::n]
    names = {c[0]: c for c in cases}
    batches = [cases[i:i + a.batch] for i in range(0, len(cases), a.batch)]
    run = Runner(out)
    right, shown, failures, known = {}, itertools.count(), [], {}
    say_lock = threading.Lock()

    def say(s):
        with say_lock:
            print(s, flush=True)
    rounds = lambda told: next((t for t in told if t.startswith('n=')), 'n=4')

    def judge(key):
        i, r = key
        got, _, err, status = run.start(batches[i], [], ['reps=2', r], True, a.seconds)
        want = sum(1 for c in batches[i] for m in 'BCL' if m not in c[1])
        if len(got) != want:
            sys.exit(f'desktop Java gave {len(got)} answers of {want} (status {status}): {err[-500:]}')
        right[key] = {x: ' '.join(v.split(' ')[:2]) if not v.startswith('FAILED') else v for x, v in got.items()}

    ways = a.ways.split(',')
    with futures.ThreadPoolExecutor(JOBS) as pool:
        list(pool.map(judge, {(i, rounds(WAYS[w][1])) for w in ways for i in range(len(batches))}))

    def explain(way, name, mode, answer):
        """The case alone, in words, three times."""
        vm, told = WAYS[way]
        told = [t for t in told if not t.startswith('modes=')] + ['modes=' + mode, 'text=1']
        w = words(run.start([names[name]], [], ['reps=2', rounds(told), 'modes=' + mode, 'text=1'], True, 300)[1])
        lines, again = [], 0
        for _ in range(3):
            got, text, err, status = run.start([names[name]], vm, told, False, 300)
            o = words(text)
            different = [x for x in w if o.get(x) != w[x]]
            if different or status or (name, mode) not in got:
                again += 1
            if not lines:
                lines = [f'     {x[0].strip()} vector {x[1]}\n       desktop {w[x][:400]}\n       ours    {str(o.get(x))[:400]}' for x in different[:3]] + ([f'     status {status} {err[-300:].strip()}'] if status else [])
        return f'     alone: {again} of 3 differ\n' + '\n'.join(lines)

    def one(job):
        way, i = job
        vm, told = WAYS[way]
        want = {x: v for x, v in right[i, rounds(told)].items() if not any(t.startswith('modes=') for t in told) or x[1] in 'l'}
        todo, got, log, starts = batches[i], {}, [], time.time()
        for attempt in range(12):
            g, text, err, status = run.start(todo, vm, told, False, a.seconds)
            got.update(g)
            log.append(text + '\n' + err)
            if re.search(r'^=end$', text, re.M):
                break
            # It ended early: at the first case without an answer. The others go on without it.
            missing = next((x for x in ((c[0], m) for c in todo for m in 'bcl') if x in want and x not in got), None)
            if missing is None:
                break
            what = 'HANG' if status in (124, 137) else 'CRASH'
            failures.append((way, missing))
            fault = next((f for f, r in KNOWN if r.search(' '.join(names[missing[0]][3:]))), None)
            if fault:
                known[fault] = known.get(fault, 0) + 1
            say(f'{what}{" (" + fault + ")" if fault else ""} {way} {missing[0]} {missing[1]} status {status}: {" ".join(names[missing[0]][3:])}\n     {(err or text)[-600:].strip()}')
            at = next(j for j, c in enumerate(todo) if c[0] == missing[0])
            todo = todo[at + 1:]
            if not todo:
                break
        same = 0
        for x, v in want.items():
            if x not in got:
                continue
            if got[x] == v or (got[x].startswith('FAILED') and v.startswith('FAILED') and got[x].split(' / ')[0] == v.split(' / ')[0]):
                same += 1
                continue
            failures.append((way, x))
            fault = next((f for f, r in KNOWN if r.search(' '.join(names[x[0]][3:]))), None)
            if fault:
                known[fault] = known.get(fault, 0) + 1
                continue
            say(f'DIFF {way} {x[0]} {x[1]}: {" ".join(names[x[0]][3:])}\n     desktop {v[:300]}\n     ours    {got[x][:300]}' + ('\n' + explain(way, x[0], x[1], got[x]) if next(shown) < a.show else ''))
        # Which of the methods became code, and what was said of the others.
        made, refused, bad = set(), {}, 0
        for t in log:
            for m in re.finditer(r'wasm jit: \S.*? b\.(\w+)\.(body|caller|loop|[bcl]\d+v)\(.*?\) @(\d+), \d+ bytecodes, (.*?)(\d+) bytes', t):
                if m[4]:
                    refused.setdefault((m[1], m[2]), m[4].strip())
                else:
                    made.add((m[1], m[2]))
            for m in re.finditer(r'wasm jit: not valid: .*|^orivon WASIX host: code .*', t, re.M):
                bad += 1
                say(f'INVALID {way} batch {i}: {m[0][:300]}')
        # Compiled, for a mode: its own method, and in a loop at least the loop.
        compiled = {x for x in want if (x[0], MODE[x[1]]) in made}
        # A method that is called often enough and yet is no code of its own was copied into who calls it: those calls do not count.
        copied = {x for x in want if x not in compiled and (x[0], MODE[x[1]]) not in refused and any((x[0], f'{x[1]}{v}v') in made for v in range(int(names[x[0]][2])))}
        left = [(x, refused.get((x[0], MODE[x[1]]), 'never compiled' if not want[x].startswith('FAILED') else 'the class is refused, as by desktop Java')) for x in want if x not in compiled and x not in copied]
        return way, len(want), same, (len(compiled), len(copied)), left, bad, time.time() - starts

    total = {}
    jobs = [(w, i) for w in ways for i in range(len(batches))]
    with futures.ThreadPoolExecutor(JOBS) as pool:
        for way, w, s, c, left, bad, t in pool.map(one, jobs):
            x = total.setdefault(way, [0, 0, 0, [], 0, 0, 0])
            x[0] += w; x[1] += s; x[2] += c[0]; x[6] += c[1]; x[3] += left; x[4] += bad; x[5] += t
    with open(out / 'left.txt', 'w') as f:
        for way in ways:
            w, s, c, left, bad, t, inside = total[way]
            why = {}
            for x, y in left:
                why[y] = why.get(y, 0) + 1
                f.write(f'{way} {x[0]} {x[1]} {y}: {" ".join(names[x[0]][3:])}\n')
            say(f'WAY {way}: {w} answers of {len(cases)} cases, {s} the same, {w - s} not; {c} compiled, {inside} copied into the caller' + (f', not: {why}' if way != 'off' else '') + f'; {bad} modules refused by the engine; {t:.0f}s')
    say(f'TOTAL {len(failures)} differ, of them by known faults: {known or 0} ({"tab" if os.environ.get("LAUNCH_TAB") else "node"}, shard {a.shard}, seeds {a.seeds})')
    sys.exit(1 if failures else 0)


main()
