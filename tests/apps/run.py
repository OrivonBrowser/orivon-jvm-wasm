#!/usr/bin/env python3
"""Runs real programs and libraries, unchanged, and holds what each prints to what desktop Java printed.

  tests/apps/run.py [--record] [--engines desktop,jit,int] [--shard k n] [--keep] [name...]

apps.json lists the programs; src/<name>/ holds the task of each (Main.java and others, `stdin`, `files/`).
--record runs desktop Java twice and writes expected/<name>.out when both agree. Without it our Java runs
(jit: as shipped, int: with -XX:-UseWasmJIT), through tests/launch.sh, so LAUNCH_TAB=1 puts it in a tab.
One line a run: name engine answer seconds peak-MB (in a tab: the seconds Java ran there and the
tab process's largest size, which with LAUNCH_TAB_FRESH=1 is this program's own). Lines are appended to $APPS_RESULTS (JSON, one a line).
Environment: what tests/run.sh takes; TIMEOUT_SCALE multiplies each limit of ours (10)."""
import argparse, hashlib, json, os, pathlib, re, shutil, subprocess, sys, tempfile, time

HERE = pathlib.Path(__file__).resolve().parent
TESTS = HERE.parent
LIB = HERE / 'lib'
MAVEN = os.environ.get('MAVEN', 'https://maven-central.storage-download.googleapis.com/maven2')
CLEAN = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS')}


def sha(path):
    h = hashlib.sha256()
    with open(path, 'rb') as f:
        for part in iter(lambda: f.read(1 << 20), b''):
            h.update(part)
    return h.hexdigest()


def fetch(spec):
    """`<sha256> <maven path or https address> [name]` -> the file in lib/, held to its hash."""
    want, where, *name = spec.split()
    file = LIB / (name[0] if name else where.rsplit('/', 1)[1])
    if not (file.is_file() and sha(file) == want):
        LIB.mkdir(exist_ok=True)
        part = file.with_name(file.name + '.part')
        url = where if where.startswith('https:') else f'{MAVEN}/{where}'
        subprocess.run(['curl', '-sSfL', '--retry', '4', '-o', str(part), url], check=True)
        if sha(part) != want:
            part.unlink()
            raise SystemExit(f'{where} does not have its hash')
        part.rename(file)
    return file


def build(app, jars, out):
    """The task's sources, compiled once by desktop javac into app.jar."""
    src = HERE / 'src' / app.get('src', app['name'])
    sources = sorted(src.rglob('*.java')) if src.is_dir() else []
    sources = [s for s in sources if 'files' not in s.relative_to(src).parts]
    if not sources:
        return None
    classes = out / 'classes'
    classes.mkdir(parents=True)
    cp = ':'.join(str(j) for j in jars) or '.'
    subprocess.run([f"{os.environ['DESKTOP_JAVA']}/bin/javac", '--release', str(app.get('release', 17)), '-encoding', 'UTF-8', '-nowarn',
                    '-proc:none', *app.get('javac', []), '-cp', cp, '-d', str(classes), *map(str, sources)], check=True, env=CLEAN, stdout=subprocess.DEVNULL)
    res = src / 'resources'
    if res.is_dir():
        shutil.copytree(res, classes, dirs_exist_ok=True)
    jar = out / 'app.jar'
    subprocess.run([f"{os.environ['DESKTOP_JAVA']}/bin/jar", '--create', '--file', str(jar), '-C', str(classes), '.'], check=True, env=CLEAN)
    return jar


def run(app, engine, jars, own, root):
    for d in ('app', 'work', 'tmp', 'home'):
        (root / d).mkdir(parents=True, exist_ok=True)
    names = []
    for j in ([own] if own else []) + jars:
        os.link(j, root / 'app' / j.name) if j.stat().st_dev == root.stat().st_dev else shutil.copy(j, root / 'app' / j.name)
        names.append(j.name)
    src = HERE / 'src' / app.get('src', app['name'])
    if (src / 'files').is_dir():
        shutil.copytree(src / 'files', root / 'work', dirs_exist_ok=True)
    if app.get('jdksrc'):
        shutil.copy(f"{os.environ['DESKTOP_JAVA']}/lib/src.zip", root / 'work' / 'src.zip')
    stdin = src / 'stdin'
    cp = ':'.join(f'@APP@/{n}' for n in names if n not in app.get('nocp', []))
    call = app.get('call') or ['-cp', cp, app.get('main', 'Main')]
    call = [c.replace('@CP@', cp) for c in call]
    vm = app.get('vm', [])
    args = ['-XX:-UsePerfData', '-Xlog:disable', '-Xlog:all=warning:stderr', *vm, *call, *app.get('args', [])]
    env = dict(CLEAN)
    env.setdefault('JSPAWNHELPER', str(pathlib.Path(env['JAVA_WASM']).parent / 'jspawnhelper.wasm'))
    scale = 1
    # A site cannot ship a file over 64 MB: such a jar goes into the site's own files in a tab.
    if any(j.stat().st_size > 64 << 20 for j in jars):
        env['TAB_APP'] = 'own'
    if engine == 'desktop':
        env['LAUNCH_JAVA'] = f"{os.environ['DESKTOP_JAVA']}/bin/java"
        args = ['-XX:+UseSerialGC', '-Xmx512m', '-Xss1m', *args]
    else:
        scale = float(os.environ.get('TIMEOUT_SCALE', 10))
        env.pop('LAUNCH_JAVA', None)
        if engine == 'int':
            env['LAUNCH_OPTIONS'] = (env.get('LAUNCH_OPTIONS', '') + ' -XX:-UseWasmJIT').strip()
    limit = int(app.get('timeout', 60) * scale)
    with open(root / 'out', 'wb') as out, open(root / 'err', 'wb') as err, open(stdin if stdin.is_file() else os.devnull, 'rb') as inp:
        began = time.time()
        p = subprocess.Popen([str(TESTS / 'launch.sh'), str(root), str(limit), *args], stdin=inp, stdout=out, stderr=err, env=env)
        _, status, usage = os.wait4(p.pid, 0)
        seconds = time.time() - began
    code = os.waitstatus_to_exitcode(status)
    text = (root / 'out').read_bytes()
    if code in (124, 137, -9):
        text += b'[timeout]\n'
    elif code:
        text += b'[exit %d]\n' % code
    # `sub`: what changes from run to run (addresses, times) is rewritten; `keep`: only the lines that match are compared.
    for pattern, to in app.get('sub', []):
        text = re.sub(pattern.encode(), to.encode(), text, flags=re.M)
    if app.get('keep'):
        text = b''.join(l for l in text.splitlines(True) if re.search(app['keep'].encode(), l) or l.startswith((b'[exit', b'[timeout')))
    if app.get('errkeep'):
        kept = b''.join(l for l in (root / 'err').read_bytes().splitlines(True) if re.search(app['errkeep'].encode(), l))
        for pattern, to in app.get('sub', []):
            kept = re.sub(pattern.encode(), to.encode(), kept, flags=re.M)
        text += kept
    mb = usage.ru_maxrss // 1024
    # In a tab the process here is the client's: the time the program ran and the tab's memory are what the browser's side wrote down.
    log = root.parent / 'tab.log'
    if engine != 'desktop' and os.environ.get('LAUNCH_TAB') and log.is_file():
        told = re.findall(r' ran (\d+) ms, the tab\'s process holds (\d+) MB \(most (\d+)\)', log.read_text(errors='replace'))
        if told:
            seconds, mb = int(told[-1][0]) / 1000, int(told[-1][2])
        log.unlink()
    return text, seconds, mb


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument('--record', action='store_true')
    ap.add_argument('--engines', default='jit')
    ap.add_argument('--shard', nargs=2, type=int)
    ap.add_argument('--keep', action='store_true')
    ap.add_argument('names', nargs='*')
    a = ap.parse_args()
    apps = json.loads((HERE / 'apps.json').read_text())
    if a.names:
        apps = [x for x in apps if x['name'] in a.names]
    if a.shard:
        apps = apps[a.shard[0] % a.shard[1]::a.shard[1]]
    results = os.environ.get('APPS_RESULTS')
    failed = 0
    for app in apps:
        name = app['name']
        out = pathlib.Path(tempfile.mkdtemp(prefix=f'app-{name}-'))
        expected = HERE / 'expected' / f'{name}.out'
        try:
            jars = [fetch(s) for s in app.get('jars', [])]
            own = build(app, jars, out)
        except (subprocess.CalledProcessError, SystemExit) as e:
            print(f'{name} - BROKEN {e}', flush=True)
            failed += 1
            continue
        engines = ['desktop'] if a.record else a.engines.split(',')
        for engine in engines:
            text, seconds, mb = run(app, engine, jars, own, out / engine)
            if a.record:
                again, _, _ = run(app, engine, jars, own, out / 'again')
                if text != again or b'[timeout]' in text or (b'[exit ' in text) != bool(app.get('exit')):
                    answer = 'UNSTABLE' if text != again else 'FAILS-ON-DESKTOP'
                    expected.unlink(missing_ok=True)
                else:
                    answer = 'recorded'
                    expected.parent.mkdir(exist_ok=True)
                    expected.write_bytes(text)
            elif app.get('native'):
                # A jar with native code only for a computer: what has to come is an error that says so.
                says = app['native'] if isinstance(app['native'], str) else 'UnsatisfiedLinkError'
                answer = 'ok' if says.encode() in text else 'FAIL'
                print('  | ' + text.decode(errors='replace')[:600].strip())
            elif not expected.is_file():
                answer = 'NO-EXPECTED'
            else:
                answer = 'ok' if expected.read_bytes() == text else 'FAIL'
            failed += answer not in ('ok', 'recorded')
            print(f'{name} {engine} {answer} {seconds:.1f}s {mb}MB', flush=True)
            if answer in ('FAIL', 'FAILS-ON-DESKTOP', 'UNSTABLE'):
                sys.stdout.write('  | ' + '\n  | '.join(text.decode(errors='replace').splitlines()[-8:]) + '\n')
                sys.stdout.write('  ! ' + '\n  ! '.join(l[:220] for l in (out / engine / 'err').read_text(errors='replace').splitlines()[:12]) + '\n')
            if results:
                with open(results, 'a') as f:
                    f.write(json.dumps({'app': name, 'engine': engine, 'answer': answer, 's': round(seconds, 1), 'mb': mb, 'tab': bool(os.environ.get('LAUNCH_TAB')), 'load': round(os.getloadavg()[0])}) + '\n')
        if a.keep:
            print(f'  kept {out}')
        else:
            shutil.rmtree(out, ignore_errors=True)
    sys.exit(1 if failed else 0)


if __name__ == '__main__':
    main()
