#!/usr/bin/env python3
"""Starts Java with every option a user may meet, here and on desktop Java, and compares what the two do.

  run.py [--out <file>] [--shard <k> <n>] [--flags product|all|none] [--only <part of an option>] [--base "<options>"]

The options are those of list.txt, one set a line (`Full: ...` runs Full.java, else Work.java), and one or two values of every flag
-XX:+PrintFlagsFinal prints: a switch the other way round, a number halved and doubled. `--flags all` takes the diagnostic and experimental ones too.
--base adds options to each run of ours. Variables as in ../run.sh. One line for each run, the faults last, exit 1 when there is one:

  same      the program answers as on desktop Java with the same options
  refused   desktop Java works, ours says why it does not start (the line it prints is beside it)
  both      both refuse, or both end alike
  more      ours works where desktop Java does not
  FAULT     anything else: another answer, a crash, a hang, an end without a word
"""
import argparse, concurrent.futures, os, re, shutil, subprocess, sys, tempfile
from pathlib import Path

HERE = Path(__file__).resolve().parent
TESTS = HERE.parent
DESKTOP = os.environ.get('DESKTOP_JAVA') or sys.exit('DESKTOP_JAVA: the folder of a desktop JDK 27')
JOBS = int(os.environ.get('JOBS', '3'))
LIMIT = int(os.environ.get('OPTIONS_TIMEOUT', '120'))
CLEAN = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS')}
# Without a file to read or a thing to attach to they say nothing here: list.txt has them with one.
SKIP = {'Flags', 'VMOptionsFile', 'OnError', 'OnOutOfMemoryError', 'ErrorFile', 'HeapDumpPath', 'PrintFlagsFinal', 'PrintFlagsInitial', 'PrintFlagsRanges'}


def start(desktop, options, program, folder, jar):
    """One run: its status, what it printed on both streams, and the names of the files it left."""
    root = Path(folder)
    for d in ('app', 'work', 'tmp', 'home'):
        (root / d).mkdir(parents=True, exist_ok=True)
    shutil.copy(jar, root / 'app/t.jar')
    for f in (HERE / 'files').glob('*'):
        shutil.copy(f, root / 'work')
    env = dict(CLEAN)
    env.pop('LAUNCH_JAVA', None)
    if desktop:
        env['LAUNCH_JAVA'] = DESKTOP + '/bin/java'
        options = ['-Xmx512m', *options]
    before = {p.name for p in (root / 'work').iterdir()}
    with open(root / 'out', 'wb') as out, open(root / 'err', 'wb') as err:
        code = subprocess.run([TESTS / 'launch.sh', root, str(LIMIT), *options, '-cp', '@APP@/t.jar', program], stdin=subprocess.DEVNULL, stdout=out, stderr=err, env=env).returncode
    code = 128 - code if code < 0 else code  # a signal, seen from here or from a shell
    text = (root / 'out').read_text(errors='replace')
    err = (root / 'err').read_text(errors='replace')
    left = sorted(re.sub(r'\d+', 'N', p.name) for p in (root / 'work').iterdir() if p.name not in before)
    shutil.rmtree(root, ignore_errors=True)
    answer = [l[l.index('@= '):] for l in text.splitlines() if '@= ' in l]
    return code, answer, text, err, left


def words(text, err):
    """The line that says why Java did not go on."""
    lines = [l for l in (err + '\n' + text).splitlines() if l.strip() and not l.startswith(('@= ', 'Picked up'))]
    for pattern in (r'(?i)unrecognized|unsupported|not supported|invalid|conflicting|improperly|error:|error occurred|too (small|large)|must be|could not|only', r'.'):
        for l in lines:
            if re.search(pattern, l) and 'Could not create the Java' not in l and 'A fatal exception has occurred' not in l:
                return l.strip()[:170]
    return ''


def flags(kinds):
    text = subprocess.run([TESTS / 'launch.sh', tempfile.mkdtemp(prefix='options-'), '60', '-XX:+UnlockDiagnosticVMOptions', '-XX:+UnlockExperimentalVMOptions', '-XX:+PrintFlagsFinal', '-version'],
                          capture_output=True, text=True, env={k: v for k, v in CLEAN.items() if k != 'LAUNCH_JAVA'}).stdout
    for line in text.splitlines():
        m = re.match(r'\s*(\w+) (\w+)\s+:?= (.*?)\s+\{([^}]*)\}', line)
        if not m or m[2] in SKIP:
            continue
        kind, name, value, of = m.groups()
        locked = [o for word, o in (('diagnostic', '-XX:+UnlockDiagnosticVMOptions'), ('experimental', '-XX:+UnlockExperimentalVMOptions')) if word in of]
        if kinds == 'product' and locked:
            continue
        if kind == 'bool':
            yield [*locked, f'-XX:{"-" if value == "true" else "+"}{name}']
        elif kind == 'double':
            yield from ([*locked, f'-XX:{name}={v}'] for v in (float(value) / 2, float(value) * 2 or 1.0))
        elif not kind.startswith('ccstr'):
            yield from ([*locked, f'-XX:{name}={v}'] for v in ((int(value) // 2, int(value) * 2) if int(value) else (1,)))


def main():
    p = argparse.ArgumentParser()
    p.add_argument('--out'), p.add_argument('--shard', nargs=2, type=int, default=(0, 1)), p.add_argument('--only', default='')
    p.add_argument('--flags', choices=('product', 'all', 'none'), default='product'), p.add_argument('--base', default='')
    a = p.parse_args()
    work = Path(tempfile.mkdtemp(prefix='options-'))
    subprocess.run([DESKTOP + '/bin/javac', '-nowarn', '-Xlint:none', '-XDsuppressNotes', '-d', work / 'classes', *HERE.glob('*.java')], check=True, env=CLEAN)
    subprocess.run([DESKTOP + '/bin/jar', '--create', '--file', work / 't.jar', '-C', work / 'classes', '.'], check=True, env=CLEAN)
    runs = []
    for line in (HERE / 'list.txt').read_text().splitlines():
        if line.strip() and not line.startswith('#'):
            m = re.match(r'(\w+): (.*)', line)
            runs.append((m[1], m[2].split()) if m else ('Work', line.split()))
    if a.flags != 'none':
        runs += [('Work', o) for o in flags(a.flags)]
    runs = [r for r in runs if a.only in ' '.join(r[1])][a.shard[0]::a.shard[1]]
    plain = {q: start(True, [], q, work / f'plain-{q}', work / 't.jar')[1] for q in ('Work', 'Full')}

    def one(n, program, options):
        d = start(True, options, program, work / f'd{n}', work / 't.jar')
        o = start(False, [*a.base.split(), *options], program, work / f'o{n}', work / 't.jar')
        why = ''
        ended = {124: 'HANG', 137: 'HANG'}.get(o[0], f'exit {o[0]}')
        if o[0] == d[0] and o[1] == d[1] and o[4] == d[4]:
            verdict = 'same' if d[0] == 0 or o[1] else 'both'
        elif d[0] != 0 and o[0] == 0 and o[1] == plain[program]:
            verdict = 'more'
        elif o[0] == 1 and not o[1] and words(o[2], o[3]):
            verdict = 'refused' if d[0] == 0 else 'both'
        else:
            verdict = 'FAULT'
            wrong = next((f'{x!r} for {y!r}' for x, y in zip(o[1] + [None], d[1] + [None]) if x != y), '')
            why = f'{ended}, desktop {d[0]}; {wrong}; left {o[4]} for {d[4]}; '
        if verdict != 'same':
            why += words(o[2], o[3])
        return f'{verdict:8}{"" if program == "Work" else program + ": "}{" ".join(options)}{" | " + why if why else ""}'

    lines = []
    with concurrent.futures.ThreadPoolExecutor(JOBS) as pool:
        for f in concurrent.futures.as_completed([pool.submit(one, n, *r) for n, r in enumerate(runs)]):
            lines.append(f.result())
            print(lines[-1], flush=True)
    shutil.rmtree(work, ignore_errors=True)
    if a.out:
        Path(a.out).write_text('\n'.join(sorted(lines)) + '\n')
    counts = {v: sum(l.startswith(v) for l in lines) for v in ('same', 'refused', 'both', 'more', 'FAULT')}
    print('options:', ', '.join(f'{n} {v}' for v, n in counts.items()))
    return 1 if counts['FAULT'] or not lines else 0


sys.exit(main())
