#!/usr/bin/env python3
"""Runs OpenJDK's own tests, those of list.txt, without jtreg: compiles each with the desktop javac and starts it; exit 0 passes.

  run.py [--java "<command>"] [--record] [--out <folder>] [<part of a path>...]

Without --java it is ours on the WASIX host (the same variables as ../run.sh). --record runs desktop Java and writes into
list.txt whether each passed here. A test listed `fail` is not counted against ours. --choose <n> writes a new list:
candidates spread over the areas, run on desktop Java until n of them pass. SHARD=<k>/<n> runs the k-th of n shares (from 1).

The sources are $JTREG_SRC (a jdk source tree's test/ folder), else $JV_ROOT/jdksrc/test, else they are fetched from the
pinned source in deps.json into ~/.cache/orivon-jtreg.
"""
import concurrent.futures, hashlib, json, os, random, re, shlex, shutil, subprocess, sys, tarfile, tempfile, time, urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
LIST = HERE / 'list.txt'
AREAS = {'jdk/java/net': 60, 'jdk/java/nio': 60, 'jdk/java/lang': 80, 'jdk/java/util/concurrent': 40, 'hotspot/jtreg/runtime': 40}
DESKTOP = os.environ.get('DESKTOP_JAVA') or sys.exit('DESKTOP_JAVA: the folder of a desktop JDK 27')
JOBS = int(os.environ.get('JOBS', '3'))
CLEAN = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS')}


def sources():
    for c in (os.environ.get('JTREG_SRC'), os.environ.get('JV_ROOT', '') and os.environ['JV_ROOT'] + '/jdksrc/test'):
        if c and Path(c, 'jdk/java').is_dir():
            return Path(c)
    cache = Path.home() / '.cache/orivon-jtreg'
    if (cache / '.whole').exists():
        return cache / 'test'
    pin = json.loads((HERE.parents[1] / 'deps.json').read_text())['sources']['jdksrc']
    cache.mkdir(parents=True, exist_ok=True)
    archive = cache / 'jdk.tar.gz'
    urllib.request.urlretrieve(pin['url'], archive)
    if hashlib.sha256(archive.read_bytes()).hexdigest() != pin['sha256']:
        sys.exit('the jdk source does not have the hash of deps.json')
    wanted = ('test/jdk/java/', 'test/hotspot/jtreg/runtime/', 'test/lib/')
    with tarfile.open(archive) as t:
        for m in t:
            rest = m.name.split('/', 1)[-1]
            if rest.startswith(wanted):
                m.name = rest
                t.extract(m, cache, filter='data')
    archive.unlink()
    (cache / '.whole').touch()
    return cache / 'test'


class Skip(Exception):
    pass


def parse(src, rel):
    """What the head of a test asks for. Skip says why this runner cannot run it."""
    path = src / rel
    text = path.read_text(errors='replace')
    head = next((c for c in re.findall(r'/\*.*?\*/', text, re.S) if re.search(r'@test\b', c)), None)
    if head is None:
        raise Skip('no @test')
    if head.count('@test') > 1 or len(re.findall(r'/\*.*?@test\b', text, re.S)) > 1 and len([c for c in re.findall(r'/\*.*?\*/', text, re.S) if '@test' in c]) > 1:
        raise Skip('several tests in one file')
    lines = [re.sub(r'^\s*\*+ ?', '', l).rstrip() for l in head.strip('/').splitlines()]
    tags = []
    for l in lines:
        m = re.match(r'\s*@(\w+)\s*(.*)', l)
        if m:
            tags.append([m.group(1), m.group(2).rstrip('\\').strip(), l.endswith('\\')])
        elif tags and tags[-1][2]:
            tags[-1][1] += ' ' + l.rstrip('\\').strip()
            tags[-1][2] = l.endswith('\\')
    t = {'libs': [], 'modules': [], 'build': [], 'runs': [], 'timeout': 60}
    for name, value, _ in tags:
        if name in ('requires', 'compile', 'clean', 'enablePreview'):
            raise Skip('@' + name)
        if name == 'key' and set(value.split()) & {'headful', 'printer', 'internet', 'intermittent', 'manual'}:
            raise Skip('@key ' + value)
        if name == 'library':
            for lib in value.split():
                root = src if lib.startswith('/test/') else src / Path(rel).parts[0] / ('jtreg' if rel.startswith('hotspot') else '')
                t['libs'].append(src.parent / lib[1:] if lib.startswith('/test/') else root / lib[1:] if lib.startswith('/') else path.parent / lib)
        if name == 'modules':
            t['modules'] += value.split()
        if name == 'build':
            t['build'] += value.split()
        if name == 'run':
            words = value.split()
            kind = words.pop(0).split('/')
            if kind[0] != 'main' or any(k.startswith(('manual', 'policy', 'java.security', 'bootclasspath', 'system')) for k in kind[1:]):
                raise Skip('@run ' + '/'.join(kind))
            for k in kind[1:]:
                if k.startswith('timeout='):
                    t['timeout'] = int(k[8:])
            vm = []
            while words and words[0].startswith('-'):
                w = words.pop(0)
                vm.append(w)
                if w in ('-cp', '-classpath', '-m', '--module-path', '-p', '--add-modules') and words:
                    raise Skip('@run with ' + w)
                if w in ('--add-exports', '--add-opens', '--add-reads', '--limit-modules', '--patch-module'):
                    vm.append(words.pop(0))
            if not words:
                raise Skip('@run without a class')
            t['runs'].append((vm, words[0], words[1:]))
    if not t['runs']:
        t['runs'] = [([], path.stem, [])]
    if any('--patch-module' in v or '-Xbootclasspath' in ' '.join(v) or '-agentlib' in ' '.join(v) or '-javaagent' in ' '.join(v) for v, _, _ in t['runs']):
        raise Skip('patches or agents')
    if 'System.loadLibrary' in text or '-Djava.library.path' in text or '-nativepath' in head:
        raise Skip('native code')
    return t


def exports(modules):
    """(for javac, for java) from @modules."""
    compile_, run = [], []
    for m in modules:
        m, _, how = m.partition(':')
        if how == '' and m.endswith('+open'):
            m, how = m[:-5], '+open'
        if '/' not in m:
            compile_ += ['--add-modules', m]
            run += ['--add-modules', m]
            continue
        compile_ += ['--add-exports', m + '=ALL-UNNAMED']
        run += ['--add-exports', m + '=ALL-UNNAMED']
        if how in ('open', '+open'):
            run += ['--add-opens', m + '=ALL-UNNAMED']
    return compile_, run


def one(src, rel, out, mode, java):
    """'pass', 'fail <why>' or 'skip <why>' for one test."""
    try:
        t = parse(src, rel)
    except Skip as e:
        return 'skip ' + str(e)
    path = src / rel
    d = out / hashlib.sha1(rel.encode()).hexdigest()[:12]
    shutil.rmtree(d, ignore_errors=True)
    root = d / 'root'
    for p in ('app/classes', 'app/src', 'work', 'tmp', 'home'):
        (root / p).mkdir(parents=True)
    for f in path.parent.iterdir():
        if f.is_file():
            shutil.copy(f, root / 'app/src' / f.name)
    compile_, run = exports(t['modules'])
    spath = os.pathsep.join(str(p) for p in [path.parent, *t['libs']])
    files = {str(path)}
    for name in t['build'] + [c for _, c, _ in t['runs']]:
        if '*' in name:
            return 'skip @build ' + name
        name = name.split('/')[-1]
        for base in [path.parent, *t['libs']]:
            f = base / (name.replace('.', '/') + '.java')
            if f.is_file():
                files.add(str(f))
                break
    r = subprocess.run([DESKTOP + '/bin/javac', '-encoding', 'UTF-8', '-nowarn', '-proc:none', '-g', '-d', str(root / 'app/classes'), '-sourcepath', spath, *compile_, *sorted(files)],
                       capture_output=True, text=True, env=CLEAN, timeout=240)
    (d / 'javac.log').write_text(r.stdout + r.stderr)
    if r.returncode:
        return 'skip javac'
    scale = int(os.environ.get('TIMEOUT_SCALE', '6' if mode == 'ours' else '1'))
    jdk = '/usr/lib/jvm/orivon' if mode == 'ours' else DESKTOP
    env = dict(os.environ, LAUNCH_JAVA='' if mode == 'ours' else java)
    # Groups and cards are the newer members of the browser's network, as run.sh's `needs: multicast`.
    if re.search(r'Multicast|NetworkInterface|joinGroup', path.read_text(errors='replace')):
        env['LAUNCH_MEMBERS'] = '1'
    with open(d / 'log', 'w') as log:
        for n, (vm, cls, args) in enumerate(t['runs'][:4]):
            sub = lambda w: w.replace('${test.src}', '@APP@/src').replace('${test.classes}', '@APP@/classes').replace('${test.jdk}', jdk)
            props = ['-Dtest.src=@APP@/src', '-Dtest.classes=@APP@/classes', '-Dtest.class.path=@APP@/classes', '-Dtest.jdk=' + jdk, '-Dcompile.jdk=' + jdk,
                     '-Dtest.java.opts=', '-Dtest.vm.opts=', '-Dtest.name=' + rel]
            call = ['bash', str(HERE.parent / 'launch.sh'), str(root), str(min(t['timeout'], 120) * scale), '-XX:-UsePerfData', *run, *props, *map(sub, vm), '-cp', '@APP@/classes', cls, *map(sub, args)]
            log.write(f'--- run {n}: {shlex.join(call[4:])}\n')
            log.flush()
            code = subprocess.run(call, env=env, stdin=subprocess.DEVNULL, stdout=log, stderr=log, start_new_session=True).returncode
            if code:
                return f'fail {"timeout" if code in (124, 137) else f"exit {code}"}'
    shutil.rmtree(root, ignore_errors=True)
    return 'pass'


def candidates(src):
    for area in AREAS:
        found = []
        for d, _, fs in os.walk(src / area):
            for f in fs:
                if f.endswith('.java') and re.search(r'@test\b', Path(d, f).read_text(errors='replace')):
                    found.append(str(Path(d, f).relative_to(src)))
        found.sort()
        random.Random(27).shuffle(found)
        good = []
        for rel in found:
            try:
                parse(src, rel)
                good.append(rel)
            except (Skip, IndexError, ValueError):
                pass
        yield area, good


def area_of(rel):
    return next((a for a in AREAS if rel.startswith(a + '/')), 'other')


def main():
    args, mode, java, out, choose, parts = sys.argv[1:], 'ours', '', None, 0, []
    while args:
        a = args.pop(0)
        if a == '--java':
            mode, java = 'command', args.pop(0)
        elif a == '--record':
            mode, java = 'record', DESKTOP + '/bin/java'
        elif a == '--choose':
            mode, java, choose = 'choose', DESKTOP + '/bin/java', int(args.pop(0))
        elif a == '--out':
            out = Path(args.pop(0)).resolve()
        elif a.startswith('-'):
            sys.exit(__doc__)
        else:
            parts.append(a)
    if mode == 'command' and '/' in java.split()[0]:
        java = os.path.abspath(java.split()[0]) + java[len(java.split()[0]):]
    if mode == 'ours':
        for v in ('JAVA_WASM', 'JAVA_HOME_IMAGE', 'SHIM'):
            os.environ.get(v) or sys.exit(v + ': see run.sh (or give --java)')
        os.environ.setdefault('JSPAWNHELPER', str(Path(os.environ['JAVA_WASM']).parent / 'jspawnhelper.wasm'))
    src = sources()
    out = out or Path(tempfile.mkdtemp(prefix='jtreg-'))
    out.mkdir(parents=True, exist_ok=True)
    began = time.time()
    with concurrent.futures.ThreadPoolExecutor(JOBS) as pool:
        if choose:
            lines = []
            for area, found in candidates(src):
                want = round(choose * AREAS[area] / sum(AREAS.values()))
                got, at = [], 0
                while len([g for g in got if g[0] == 'pass']) < want and at < len(found):
                    batch = found[at:at + JOBS * 4]
                    at += len(batch)
                    got += [(r.split()[0], rel) for rel, r in zip(batch, pool.map(lambda rel: one(src, rel, out, mode, java), batch))]
                    print(f'{area}: {sum(g[0] == "pass" for g in got)}/{want} pass of {at} tried', flush=True)
                lines += [f'{v} {rel}' for v, rel in got if v != 'skip']
            LIST.write_text(''.join(l + '\n' for l in sorted(lines, key=lambda l: l.split()[1])))
            print(f'list.txt: {len(lines)} tests, {sum(l.startswith("pass") for l in lines)} pass on desktop Java ({time.time() - began:.0f}s)')
            return 0
        listed = [l.split() for l in LIST.read_text().splitlines() if l.strip()]
        listed = [(v, rel) for v, rel in listed if not parts or any(p in rel for p in parts)]
        if mode != 'record':
            listed = [(v, rel) for v, rel in listed if v == 'pass']
        if os.environ.get('SHARD'):
            k, n = map(int, os.environ['SHARD'].split('/'))
            listed = listed[k - 1::n]
        results = list(zip(listed, pool.map(lambda x: one(src, x[1], out, 'ours' if mode == 'ours' else mode, java), listed)))
    ok = [rel for (_, rel), r in results if r == 'pass']
    for area in [*AREAS, 'other']:
        here = [(rel, r) for (_, rel), r in results if area_of(rel) == area]
        if here:
            print(f'{area}: {sum(r == "pass" for _, r in here)}/{len(here)} passed')
    if mode == 'record':
        new = {rel: r.split()[0] for (_, rel), r in results}
        LIST.write_text(''.join(f'{new.get(rel, v) if new.get(rel) != "skip" else "fail"} {rel}\n' for v, rel in (l.split() for l in LIST.read_text().splitlines())))
    else:
        for (_, rel), r in results:
            if r != 'pass':
                print(f'  {r}: {rel}  ({out / hashlib.sha1(rel.encode()).hexdigest()[:12]}/log)')
    print(f'total: {len(ok)} ok, {len(results) - len(ok)} failed ({time.time() - began:.0f}s); logs in {out}')
    return 0 if ok and len(ok) == len(results) else 1


if __name__ == '__main__':
    sys.exit(main())
