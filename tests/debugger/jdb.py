#!/usr/bin/env python3
"""A debugger on Java: desktop Java's jdb attaches over TCP to a Debuggee run by our Java and by desktop Java, with the same commands, and must be told the same.

  jdb.py [steps|changes|traces]... [<option of the virtual machine>...]

steps: breakpoints, steps, watches, exceptions and values. changes: a class replaced while it runs, frames popped, threads and monitors. traces: every
method that is entered and left, natives among them. Without a name, all three.

Variables as in ../run.sh. Prints both answers' first difference; exit 0 when there is none."""
import os, re, select, shutil, subprocess, sys, tempfile, time
from pathlib import Path

HERE = Path(__file__).resolve().parent
DESKTOP = os.environ.get('DESKTOP_JAVA') or sys.exit('DESKTOP_JAVA: the folder of a desktop JDK 27')
CLEAN = {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS', 'LAUNCH_JAVA')}
SCENES = {'steps': ('Debuggee', ['stop at Debuggee:16', 'stop in Debuggee.fail', 'watch Debuggee.field', 'catch java.lang.IllegalStateException', 'run',
            'where', 'print field', 'print this.field', 'clear Debuggee:16', 'unwatch Debuggee.field', 'step', 'next', 'locals', 'dump this', 'dump array', 'print array[1]', 'eval count', 'set field = 40', 'print field',
            'step up', 'classes', 'class Debuggee', 'methods Debuggee', 'fields Debuggee', 'stop in Debuggee.twice', 'cont', 'where', 'print x', 'threads', 'step', 'step', 'locals', 'clear Debuggee.twice', 'cont',
            'where', 'next', 'cont', 'where', 'print e', 'ignore java.lang.IllegalStateException', 'cont']),
    'changes': ('Changing', ['stop in Changing.shown', 'run', 'where', 'threads', 'where @waiting@', 'where all', 'threadlocks @waiting@', 'threadlocks @main@', 'lock Changing.lock', 'lock Changing.inner', 'print Changing.lock',
        'interrupt @waiting@', 'redefine Changing @NEW@/Changing.class', 'stop in Changing.value', 'cont', 'where', 'list', 'locals', 'step', 'locals', 'set a = 500', 'step up', 'clear Changing.value', 'stop in Changing.value', 'cont',
        'where', 'cont', 'where', 'up', 'locals', 'down', 'clear Changing.value', 'eval Changing.value(7)', 'eval Changing.down(5)', 'stop in Changing.bottom', 'cont', 'next', 'locals', 'next', 'next', 'next', 'cont']),
    'traces': ('Changing', ['stop in Changing.bottom', 'run', 'threads', 'exclude jdk.*,sun.*', 'trace go methods @main@', 'step', 'step', 'step', 'step', 'step up', 'untrace methods', 'trace go method exits @main@', 'next', 'next', 'untrace', 'cont'])}

def session(desktop, options, program, commands):
    root = Path(tempfile.mkdtemp(prefix='jdb-'))
    for d in ('app', 'work', 'tmp', 'home'):
        (root / d).mkdir()
    subprocess.run([DESKTOP + '/bin/javac', '-g', '-d', root / 'app', HERE / f'{program}.java'], check=True, env=CLEAN)
    if program == 'Changing':  # the class it is changed for
        (root / 'new').mkdir()
        (root / 'new/Changing.java').write_text((HERE / 'Changing.java').read_text().replace('int a = x + 1; // first', 'int a = x + 2; // second'))
        subprocess.run([DESKTOP + '/bin/javac', '-g', '-d', root / 'new', root / 'new/Changing.java'], check=True, env=CLEAN)
    env = {**CLEAN, **({'LAUNCH_JAVA': DESKTOP + '/bin/java'} if desktop else {})}
    java = subprocess.Popen([HERE.parent / 'launch.sh', root, '300', *options, '-agentlib:jdwp=transport=dt_socket,server=y,suspend=y,address=127.0.0.1:0', '-cp', '@APP@', program],
                            stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, text=True, env=env)
    port, printed = None, []
    for line in java.stdout:
        found = re.search(r'Listening for transport dt_socket at address: (\d+)', line)
        if found:
            port = found[1]
            break
        printed.append(line)
    if port is None:
        return ''.join(printed) + '\nno debugger port\n'
    jdb = subprocess.Popen([DESKTOP + '/bin/jdb', '-J-Duser.language=en', '-connect', f'com.sun.jdi.SocketAttach:hostname=127.0.0.1,port={port}'], stdin=subprocess.PIPE, stdout=subprocess.PIPE, stderr=subprocess.STDOUT, env=CLEAN)

    def read(quiet, limit):
        """What jdb prints until it has been quiet for a while after a prompt."""
        text, end = b'', time.time() + limit
        while time.time() < end:
            if select.select([jdb.stdout], [], [], quiet)[0]:
                got = os.read(jdb.stdout.fileno(), 65536)
                if not got:
                    break
                text += got
            elif re.search(rb'(?:^|\n)(?:> |[\w-]+\[\d+\] )$', text) or text.endswith((b'> ', b'] ')):
                break
        return text.decode(errors='replace')

    told = [read(3, 60)]
    for asked in commands:
        c = asked
        if jdb.poll() is not None or 'The application exited' in told[-1]:
            break
        # jdb names a thread by a number, which `threads` tells: @main@ is that of the thread main.
        c = re.sub(r'@(\w+)@', lambda m: next(iter(re.findall(rf'\)(0x[0-9a-f]+|\d+) +{m[1]} ', ''.join(told))), m[0]) if m[1] != 'NEW' else str(root / 'new'), c)
        try:
            jdb.stdin.write((c + '\n').encode()); jdb.stdin.flush()
        except BrokenPipeError:
            break
        # A command that lets the program go on is answered twice: by the prompt at once, and when it stops.
        told.append(f'--- {asked}\n' + read(6 if c.split()[0] in ('run', 'cont', 'step', 'next', 'reenter') else 1.5, 90))
    try:
        jdb.stdin.close()
    except BrokenPipeError:
        pass
    try:
        jdb.wait(30)
    except subprocess.TimeoutExpired:
        jdb.kill()
    try:
        out, _ = java.communicate(timeout=60)
    except subprocess.TimeoutExpired:
        java.kill(); out, _ = java.communicate(); out += '\nthe program did not end'
    shutil.rmtree(root, ignore_errors=True)
    text = ''.join(told) + '\n=== the program\n' + out + f'\nstatus {java.returncode}\n'
    # Ids, and the class list and the VM's own threads, are each Java's own.
    text = re.sub(r'(--- classes\n).*?(?=--- )', r'\1', text, flags=re.S)
    text = re.sub(r'instance of ([\w.$\[\]]+)\s*\(id=\d+\)', r'instance of \1', text)
    text = re.sub(r'\(id=\d+\)|0x[0-9a-f]+|@[0-9a-f]+', 'ID', text)
    text = re.sub(r'\n *\([\w.$]+\)(?:ID|\d+) +(?!main |other )[^\n]*', '', text)
    text = re.sub(r'(?m)^( *\([\w.$]+\))\d+ ', r'\1ID ', text)
    text = re.sub(r'[ \t]+', ' ', re.sub(r'(?m)^(?:Initializing jdb|Set uncaught|Set deferred|VM Started).*\n', '', text))
    text = re.sub(r'\A[>\s]+', '', text)
    return text


names = [a for a in sys.argv[1:] if a in SCENES] or list(SCENES)
options = [a for a in sys.argv[1:] if a not in SCENES]
keep = os.environ.get('JDB_KEEP')  # a path: both answers are kept there, and desktop Java's is taken from there when it is
bad = 0
for name in names:
    program, commands = SCENES[name]
    known = Path(f'{keep}.{name}.desktop') if keep else None
    wanted = known.read_text() if known and known.exists() else session(True, [], program, commands)
    got = session(False, options, program, commands)
    if keep:
        known.write_text(wanted); Path(f'{keep}.{name}.ours').write_text(got)
    if wanted != got:
        a, b = wanted.splitlines(), got.splitlines()
        at = next((i for i, (x, y) in enumerate(zip(a, b)) if x != y), min(len(a), len(b)))
        print(f'{name}: differs at line', at, '\ndesktop:\n ', '\n  '.join(a[max(0, at - 6):at + 8]), '\nours:\n ', '\n  '.join(b[max(0, at - 6):at + 14]))
        bad = 1
    else:
        print(f'{name}: {len(commands)} commands answered alike, {len(wanted.splitlines())} lines')
sys.exit(bad)
