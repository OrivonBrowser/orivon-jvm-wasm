#!/usr/bin/env python3
"""Does a test notice when the compiler of hot methods is wrong? Changes port/jit/wasmJit.cpp in one place at a time and runs the tests on each.

  mutate.py list                     every change: its number, place, function, kind, what stands there and what is put there
  mutate.py build                    one java.wasm that holds all of them; the environment's WASMJIT_MUTANT=<n> chooses one, 0 none
  mutate.py reach                    which program runs into which change, and for a part of a condition also gets another value from it: each
                                     change is then tried only with those
  mutate.py pick <count> [<commit>]  that many numbers, one a line, spread over all functions; the lines that are new since <commit> have a double share
  mutate.py run <k> <n> [<ids>...]   shard k of n (from 0): a line for each change, `KILLED <n> <test> <how>`, `SURVIVED <n>`,
                                     `UNREACHED <n>`, or `LEFT <n> <tests>` when MUTATE_SECONDS were over; run again it goes on with the other tests; exit 0. It goes on after those that are in its file already. ids: only those numbers, from-to, or @<file>.
                                     At the end it says which of the shard are done and which are not, also in <its file>.done
  mutate.py plain                    each program three times without a change: what is not right each time says nothing about a change
  mutate.py table                    counts from the lines of all shards in $MUTATE_OUT, and each change that no test noticed

It needs a finished build ($JV_ROOT/build, scripts/dist.sh), KIT, SHIM, DESKTOP_JAVA and JAVA_HOME_IMAGE. MUTATE_OUT is where it
puts things ($JV_ROOT/mutate). JOBS (3) changes are tried at once. MUTATE_TESTS: areas and programs (jit lang threads gc fuzz bytes; bytes is
every 12th case of tests/bytecode). MUTATE_LOG names the file of the results: another set of tests is another file.
A program that ends wrongly is run again: only what is wrong two times of three counts, or what has not ended after four times as long and 20 s.
A changed compiler may make a module the engine refuses, and Java then interprets: that prints the right answer, so a program's
run counts as failed as well when the compiler or the host says that code was refused.
"""
import concurrent.futures, json, os, re, shutil, subprocess, sys, threading, time
from pathlib import Path

HERE = Path(__file__).resolve().parent
TESTS = HERE.parent / 'tests'
JV = Path(os.environ.get('JV_ROOT') or sys.exit('JV_ROOT: where the build is'))
OUT = Path(os.environ.get('MUTATE_OUT', JV / 'mutate'))
SOURCES = ['port/jit/wasmJit.cpp', 'jvm:src/hotspot/cpu/zero/stack_zero.cpp']
JOBS = int(os.environ.get('JOBS', '3'))

# What an instruction becomes: one with the same operands and result, so that the module stays one the engine takes.
OPS = {
    'i32_add': 'i32_sub', 'i32_sub': 'i32_add', 'i32_mul': 'i32_add', 'i32_div_s': 'i32_rem_s', 'i32_rem_s': 'i32_div_s',
    'i32_and': 'i32_or', 'i32_or': 'i32_xor', 'i32_xor': 'i32_or', 'i32_shl': 'i32_shr_u', 'i32_shr_s': 'i32_shr_u', 'i32_shr_u': 'i32_shr_s',
    'i32_eq': 'i32_ne', 'i32_ne': 'i32_eq', 'i32_lt_s': 'i32_le_s', 'i32_le_s': 'i32_lt_s', 'i32_gt_s': 'i32_ge_s', 'i32_ge_s': 'i32_gt_s',
    'i32_ge_u': 'i32_gt_u', 'i32_gt_u': 'i32_ge_u', 'i32_lt_u': '0x4d', 'i32_eqz': '0x01', 'i64_eqz': 'i32_wrap',
    'i64_add': 'i64_sub', 'i64_sub': 'i64_add', 'i64_mul': 'i64_add', 'i64_div_s': 'i64_rem_s', 'i64_rem_s': 'i64_div_s',
    'i64_and': 'i64_or', 'i64_or': 'i64_xor', 'i64_xor': 'i64_or', 'i64_shl': 'i64_shr_u', 'i64_shr_s': 'i64_shr_u', 'i64_shr_u': 'i64_shr_s',
    'i64_eq': 'i64_ne', 'i64_ne': 'i64_eq', 'i64_lt_s': 'i64_le_s', 'i64_le_s': 'i64_lt_s', 'i64_gt_s': 'i64_ge_s', 'i64_ge_s': 'i64_gt_s',
    'f32_eq': 'f32_ne', 'f32_ne': 'f32_eq', 'f32_lt': 'f32_le', 'f32_le': 'f32_lt', 'f32_gt': 'f32_ge', 'f32_ge': 'f32_gt',
    'f64_eq': 'f64_ne', 'f64_ne': 'f64_eq', 'f64_lt': 'f64_le', 'f64_le': 'f64_lt', 'f64_gt': 'f64_ge', 'f64_ge': 'f64_gt',
    'f32_add': 'f32_sub', 'f32_sub': 'f32_add', 'f32_mul': 'f32_div', 'f32_div': 'f32_mul', 'f32_neg': '0x8b',
    'f64_add': 'f64_sub', 'f64_sub': 'f64_add', 'f64_mul': 'f64_div', 'f64_div': 'f64_mul', 'f64_neg': 'f64_abs', 'f64_abs': 'f64_neg', 'f64_sqrt': 'f64_abs',
    'i64_extend_s': 'i64_extend_u', 'i64_extend_u': 'i64_extend_s', 'i32_extend8': 'i32_extend16', 'i32_extend16': 'i32_extend8',
    'i32_load8_s': 'i32_load8_u', 'i32_load8_u': 'i32_load8_s', 'i32_load16_s': 'i32_load16_u', 'i32_load16_u': 'i32_load16_s',
    'i32_store8': 'i32_store16', 'i32_store16': 'i32_store8', 'i64_from_f64': '0xb0', 'i32_from_f32': '0xa8', 'f32_from_i32': 'f32_from_bits', 'f64_from_i64': 'f64_from_bits',
    'f32_from_bits': 'f32_from_i32', 'f64_from_bits': 'f64_from_i64', 'f32_from_i64': '0xb5', 'f64_from_i32': '0xb8',
}
NUMBERS = {'0x8b': '0x8c', '0x9b': '0x9c', '0x9c': '0x9b', '0x9e': '0x9d', '0x67': '0x68', '0x68': '0x67', '0x69': '0x67', '0x79': '0x7a', '0x7a': '0x79', '0x7b': '0x79',
           '0x11': None, '0xffff': '0xff', '0x10': None}
# What only tells somebody, or ends the program, or is the C++ language's own.
QUIET = re.compile(r'PrintWasmJIT|note_slow|tty->|fatal\(|guarantee\(|ResourceMark|STATIC_ASSERT|static_assert|pthread_mutex')
QUIET_FUNCTIONS = {'note_slow'}
HEAD = '''
#include <fcntl.h>
#include <stdio.h>
#include <stdlib.h>
#include <unistd.h>
// A change's number: that one is made. -1: none is, and /tmp/hits gets the number of each that would have made a difference where it stands.
static int mutant_now = getenv("WASMJIT_MUTANT") != nullptr ? atoi(getenv("WASMJIT_MUTANT")) : 0;
static __attribute__((noinline)) void mutant_hit(int id) {
  static volatile char seen[8192];
  if (seen[id]) return;
  seen[id] = 1;
  char line[16];
  int file = open("/tmp/hits", O_WRONLY | O_CREAT | O_APPEND, 0644), n = snprintf(line, sizeof(line), "%d\\n", id);
  if (file < 0) return;
  if (write(file, line, n) != n) abort();
  close(file);
}
static inline bool MUT(int id) {
  if (__builtin_expect(mutant_now == 0, 1)) return false;
  if (mutant_now < 0) mutant_hit(id);
  return mutant_now == id;
}
template <typename Was, typename Now> static inline bool mutant_value(int id, Was was, Now now) {
  if (__builtin_expect(mutant_now == 0, 1)) return was();
  if (mutant_now == id) return now();
  bool value = was();
  if (mutant_now < 0 && now() != value) mutant_hit(id);
  return value;
}
'''



def blank(text):
    """The same text, as long, without comments, strings and preprocessor lines."""
    out = list(text)
    def wipe(a, b):
        for i in range(a, b):
            if out[i] != '\n': out[i] = ' '
    for m in re.finditer(r'//[^\n]*|/\*.*?\*/|"(?:\\.|[^"\\\n])*"|\'(?:\\.|[^\'\\\n])\'|^[ \t]*#(?:[^\n]*\\\n)*[^\n]*', text, re.S | re.M):
        wipe(m.start(), m.end())
    return ''.join(out)


def value_of(n, was, now):
    # What changes something may not be asked twice.
    if re.search(r'\+\+|--|\w\(', now): return f' (MUT({n}) ? ({now}) : ({was})) '
    return f' mutant_value({n}, [&]() -> bool {{ return {was}; }}, [&]() -> bool {{ return {now}; }}) '


def close_of(code, at):
    """The place of the bracket that closes the one at `at`."""
    depth = 0
    for i in range(at, len(code)):
        if code[i] in '([{': depth += 1
        elif code[i] in ')]}':
            depth -= 1
            if depth == 0: return i
    raise ValueError(at)


def split(code, a, b, sign):
    """The operands of && or || at the top of code[a:b]."""
    parts, depth, begin, i = [], 0, a, a
    while i < b:
        c = code[i]
        if c in '([{': depth += 1
        elif c in ')]}': depth -= 1
        elif depth == 0 and code.startswith(sign, i):
            parts.append((begin, i)); begin = i + 2; i += 1
        i += 1
    return parts + [(begin, b)]


def functions(code):
    """(name, start, end) of each function's body."""
    found, i = [], 0
    pattern = re.compile(r'([~\w]+)\s*\([^;{}]*\)\s*(?:const)?\s*(?::[^{};]*)?\{', re.S)
    while True:
        m = pattern.search(code, i)
        if not m: return found
        if m.group(1) in ('if', 'for', 'while', 'switch', 'defined'): i = m.start() + 1; continue
        a = m.end() - 1; b = close_of(code, a)
        found.append((m.group(1), a, b)); i = b


def find(path, text, first):
    """The changes of one source, numbered from `first`: [{id, line, function, kind, was, now}], and the edits that make them."""
    code = blank(text); found, edits = [], []
    def add(a, b, function, kind, was, now, make, rank):
        n = first + len(found)
        found.append({'id': n, 'file': path, 'line': text.count('\n', 0, a) + 1, 'function': function, 'kind': kind, 'was': ' '.join(was.split())[:110], 'now': ' '.join(now.split())[:110]})
        edits.append((a, b, rank, lambda inner, n=n: make(inner, n)))
    for name, a, b in functions(code):
        if name in QUIET_FUNCTIONS: continue
        # Instructions.
        for m in re.finditer(r'\bop_(\w+)\b', code[a:b]):
            s, e = a + m.start(), a + m.end(); before = code[:s].rstrip()
            if m.group(1) not in OPS or before.endswith('case'): continue
            now = OPS[m.group(1)]; now = now if now.startswith('0x') else 'op_' + now
            add(s, e, name, 'instruction', m.group(0), now, lambda t, n, now=now: f'(MUT({n}) ? (int) {now} : (int) {t})', 0)
        for m in re.finditer(r'\bop\((0x\w+)\)|, (0x\w+),|\bi32\((0xffff)\)', code[a:b]):
            g = 1 if m.group(1) else 2 if m.group(2) else 3; was = m.group(g)
            if NUMBERS.get(was) is None: continue
            add(a + m.start(g), a + m.end(g), name, 'instruction', was, NUMBERS[was], lambda t, n, now=NUMBERS[was]: f'(MUT({n}) ? {now} : {t})', 0)
        # Conditions: each operand as if it were not asked, each comparison a step off, and the whole one the other way.
        for m in re.finditer(r'\bif \(', code[a:b]):
            s = a + m.end() - 1; e = close_of(code, s); s += 1; cond = code[s:e]
            line = text[text.rfind('\n', 0, s) + 1:text.find('\n', e)]
            if QUIET.search(cond) or re.search(r'if \(PrintWasmJIT', line) or re.search(r'[^=!<>]=[^=]', cond): continue
            if text[e + 1:e + 12].strip().startswith(('fatal', 'tty', 'note')): continue
            sign = '||' if len(split(code, s, e, '||')) > 1 else '&&' if len(split(code, s, e, '&&')) > 1 else None
            for x, y in split(code, s, e, sign) if sign else [(s, e)]:
                part = text[x:y]
                if sign:
                    now = 'false' if sign == '||' else 'true'
                    add(x, y, name, 'operand', part, now, lambda t, n, now=now: f' mutant_value({n}, [&]() -> bool {{ return static_cast<bool>({t}); }}, [&]() -> bool {{ return {now}; }}) ', 2)
                c = re.findall(r'(?<![<>\-=!])(<=|>=|<|>)(?![<>=])', code[x:y])
                if len(c) == 1 and '->' not in code[x:y].replace('->', '') and 'cast' not in part and '&&' not in part and '||' not in part:
                    other = {'<': '<=', '<=': '<', '>': '>=', '>=': '>'}[c[0]]
                    at = re.search(r'(?<![<>\-=!])(<=|>=|<|>)(?![<>=])', code[x:y])
                    now = part[:at.start()] + other + part[at.end():]
                    add(x, y, name, 'boundary', part, now, lambda t, n, now=now: value_of(n, t, now), 1)
            add(s, e, name, 'condition', text[s:e], f'!({text[s:e]})', lambda t, n: f'MUT({n}) != static_cast<bool>({t})', 3)
        # Statements: calls and assignments that are left out.
        for m in re.finditer(r'(?<=[;{})])(\s*(?:else\s+)?)((?:[\w\]\[.*&()+\-]|->|::)+?)(\(| (?:[|&^+\-]|<<|>>)?= )', code[a:b]):
            s = a + m.start(2); head = m.group(2); before = code[a:a + m.start()]
            if before.endswith(')'):
                # Only behind the head of an if or a loop does a statement begin there.
                depth, i = 0, len(before) - 1
                while depth or i == len(before) - 1:
                    depth += {')': 1, '(': -1}.get(before[i], 0); i -= 1
                if not re.search(r'\b(if|for|while)\s*$', before[:i + 1]): continue
            if not re.match(r'[A-Za-z_*:]', head) or head.startswith('alignas') or code[a:s].count('(') != code[a:s].count(')'): continue
            if re.match(r'(if|for|while|switch|return|else|do|case|default|new|delete|COMPARE|PUSH|KEEP|ACCESS|UNALIGNED|CHANGE)\b', head): continue
            # After the `)` of a condition, a loop's head or a cast.
            e = s
            depth = 0
            while code[e] != ';' or depth:
                if code[e] in '([{': depth += 1
                elif code[e] in ')]}': depth -= 1
                if depth < 0: break
                e += 1
            if depth < 0 or '{' in code[s:e]: continue
            stmt = text[s:e]
            if QUIET.search(stmt): continue
            assignment = m.group(3) != '('
            # What only puts one instruction into the code leaves a module that no engine takes: one of these is enough, below.
            if not assignment and re.match(r'(op|op_index|get|set|tee|i32|i64|access|atomic|begin|otherwise|end|use|call|call_slot|call_own|call_method|branch|pop_use|push|pop|leave_function|add|content|module|segments|names|position|path|post|ops)\b', head): continue
            if assignment and re.match(r'\w+$', head) and not head.startswith('_') and re.search(r'(?:int|bool|address|intptr_t|\*|Vars|Method\*|Klass\*)\s+' + head + r'\s*;', code[a:s]): continue
            if '*' == head[:1] and not assignment: continue
            add(s, e + 1, name, 'left out', stmt, '', lambda t, n: f'do {{ if (!MUT({n})) {t} }} while (0);', 4)
    return found, edits


def render(text, edits):
    """All edits at once: they are nested or apart."""
    edits = sorted(edits, key=lambda e: (e[0], -e[1], -e[2]))
    at = 0
    def part(a, b, i):
        out, pos = [], a
        while i < len(edits) and edits[i][0] < b:
            s, e, _, make = edits[i]
            assert e <= b, text[s:e]
            out.append(text[pos:s])
            inner, i = part(s, e, i + 1)
            out.append(make(inner)); pos = e
        out.append(text[pos:b])
        return ''.join(out), i
    return part(0, len(text), 0)[0]


def source(name):
    return (JV / 'jdksrc' / name[4:]) if name.startswith('jvm:') else HERE.parent / name


def everything():
    found, files = [], {}
    for name in SOURCES:
        text = source(name).read_text()
        more, edits = find(name, text, len(found) + 1)
        found += more
        body = render(text, edits)
        # The host does not always say when the engine takes no module, and Java then interprets: this build says it itself.
        body = body.replace('if (PrintWasmJIT) {\n    ResourceMark rm;\n    tty->print_cr("wasm jit: not valid', 'fputs("wasm jit: refused module\\n", stderr);\n  if (PrintWasmJIT) {\n    ResourceMark rm;\n    tty->print_cr("wasm jit: not valid')
        # After the last #include, which ends what the switch may not come before.
        last = [m.end() for m in re.finditer(r'^#include[^\n]*\n', body, re.M)][-1]
        files[name] = body[:last] + HEAD + body[last:]
    return found, files


def build():
    found, files = everything()
    (OUT / 'src').mkdir(parents=True, exist_ok=True)
    made = []
    for name, body in files.items():
        to = OUT / 'src' / Path(name).name
        to.write_text(body); made.append(str(to))
    (OUT / 'list.json').write_text(json.dumps(found, indent=0))
    subprocess.run(['bash', str(HERE / 'coverage.sh'), 'link', str(OUT / 'java.wasm'), '-Wno-c++11-narrowing -Wno-everything', *made], check=True)
    print(f'{len(found)} changes in {OUT}/java.wasm')


# ---- running ---------------------------------------------------------------

def head(path, key, default=''):
    m = re.search(rf'^// *{key}: *(.*)$', path.read_text(), re.M)
    return m.group(1).strip() if m else default


class Program:
    def __init__(self, name, jars, args, expected, limit): self.name, self.jars, self.args, self.expected, self.limit = name, jars, args, expected, limit


def clean():
    return {k: v for k, v in os.environ.items() if k not in ('JAVA_TOOL_OPTIONS', '_JAVA_OPTIONS', 'JDK_JAVA_OPTIONS')}


def programs():
    """The programs of the areas, compiled once, random ones and cases of tests/bytecode, whose answers desktop Java gives here."""
    java = os.environ['DESKTOP_JAVA'] + '/bin/'; made = OUT / 'classes'; result = []
    for area in os.environ.get('MUTATE_TESTS', 'jit lang threads gc fuzz bytes').split():
        area, _, only = area.partition('/')
        if area in ('fuzz', 'bytes'): result += [p for p in (random_programs if area == 'fuzz' else every_bytecode)(java) if not only or p.name == f'{area}/{only}']; continue
        by = {}
        for f in sorted((TESTS / area).glob('*.java')): by.setdefault(head(f, 'release', '17'), []).append(f)
        for release, files in by.items():
            jar = made / f'{area}-{release}.jar'
            d = made / f'{area}-{release}'; shutil.rmtree(d, ignore_errors=True); d.mkdir(parents=True)
            subprocess.run([java + 'javac', '--release', release, '-nowarn', '-proc:none', '-d', d, *files], check=True, env=clean(), stderr=subprocess.DEVNULL)
            subprocess.run([java + 'jar', '--create', '--file', jar, '-C', d, '.'], check=True, env=clean())
            for f in files:
                if (only and f.stem != only) or not f.with_suffix(".expected").exists(): continue
                args = ['-XX:-UsePerfData', '-Xlog:disable', '-Xlog:all=warning:stderr', *head(f, 'vm').split(), '-cp', '/app/' + jar.name, f.stem, *head(f, 'args').split()]
                result.append(Program(f'{area}/{f.stem}', [jar], args, f.with_suffix('.expected').read_text(), int(head(f, 'timeout', '60')) * 6))
    return result


def random_programs(java):
    """Seeds 1 to 6 of tests/fuzz, two to a run, each run under a set of options of its own (FuzzRun.CONFIGS)."""
    d = OUT / 'classes/fuzz'
    if not (d / 'done').exists():
        subprocess.run(['bash', str(TESTS / 'fuzz/fuzz.sh'), '1-6'], check=True, stdout=subprocess.DEVNULL, env={**clean(), 'FUZZ_BUILD': str(d), 'FUZZ_CONFIGS': 'inline', 'FUZZ_CMD': ''})
        subprocess.run([java + 'jar', '--create', '--file', d / 'fuzz.jar', '-C', d / 'classes', '.'], check=True, env=clean()); (d / 'done').touch()
    common = ['--add-exports', 'java.base/jdk.internal.misc=ALL-UNNAMED', '-Duser.language=en', '-Duser.country=US', '-Dfile.encoding=UTF-8', '-Dstdout.encoding=UTF-8', '-Dfuzz.strict=false']
    host = ['-Xmx256m', '-XX:+UseSerialGC', '-XX:-OmitStackTraceInFastThrow', '-XX:+UnlockDiagnosticVMOptions', '-XX:+IgnoreUnrecognizedVMOptions', '-XX:-UseLibmIntrinsic',
            '-XX:DisableIntrinsic=_dsin,_dcos,_dtan,_dlog,_dlog10,_dexp,_dpow,_dsinh,_dtanh,_dcbrt,_arraycopy']
    result = []
    for name, first, options in (('inline', 1, '-XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60 -Xmn2m'), ('eager', 3, '-XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1 -Xmn2m'),
                                 ('noinline', 5, '-XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60 -XX:-WasmJITInline -Xmn1m')):
        names = [f'F{i}' for i in range(first, first + 2) if (d / f'classes/F{i}.class').exists()]
        said = [answers(subprocess.run([java + 'java', how, *host, *common, '-cp', d / 'fuzz.jar', 'Rt', 'run', *names], check=True, env=clean(), stdout=subprocess.PIPE).stdout.decode()) for how in ('-Xint', '-XX:TieredStopAtLevel=1')]
        result.append(Program('fuzz/' + name, [d / 'fuzz.jar'], [*options.split(), *common, '-cp', '/app/fuzz.jar', 'Rt', 'run', *names], {k: v for k, v in said[0].items() if said[1].get(k) == v}, 900))
    return result


def every_bytecode(java):
    """Every 12th case of tests/bytecode, and of its random flow, compiled at the first call and when hot."""
    d = OUT / 'classes/bytes'; tests = TESTS / 'bytecode'
    if not (d / 'done').exists():
        for part, files in (('rt', tests / 'rt'), ('gen', tests)):
            (d / part).mkdir(parents=True, exist_ok=True)
            subprocess.run([java + 'javac', '-nowarn', '-encoding', 'UTF-8', '-d', d / part, *sorted(files.glob('*.java'))], check=True, env=clean())
        subprocess.run([java + 'java', f'-Drt={d}/rt', '-cp', d / 'gen', 'Gen', d / 'cases', '1', '60'], check=True, env=clean(), stdout=subprocess.DEVNULL)
        subprocess.run([java + 'jar', '--create', '--file', d / 'rt.jar', '-C', d / 'rt', '.'], check=True, env=clean())
        cases = [l.split(' ', 4) for l in (d / 'cases/cases.txt').read_text().splitlines()]
        # Cases of thousands of locals or blocks take as long as hundreds of others.
        (d / 'list').write_text(''.join(' '.join(c[:3]) + '\n' for c in [c for c in cases if c[3] not in ('size', 'deep', 'over')][5::12])); (d / 'done').touch()
    result = []
    for name, options, told in (('eager', '-XX:WasmJITCallThreshold=1 -XX:WasmJITLoopThreshold=1', ['reps=4']), ('late', '-XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60', ['reps=6', 'calls=70', 'n=12'])):
        rounds = [t for t in told if t.startswith('n=')]
        said = subprocess.run([java + 'java', '-Xint', '-XX:-OmitStackTraceInFastThrow', '-Xss1m', '-cp', d / 'rt.jar', 'rt.Run', d / 'cases/cases.zip', d / 'list', 'reps=2', *rounds], check=True, env=clean(), stdout=subprocess.PIPE).stdout.decode()
        result.append(Program('bytes/' + name, [d / 'rt.jar', d / 'cases/cases.zip', d / 'list'], ['-XX:-OmitStackTraceInFastThrow', *options.split(), '-cp', '/app/rt.jar', 'rt.Run', '/app/cases.zip', '/app/list', *told], Cases({k: v if v.startswith('FAILED') else ' '.join(v.split(' ')[:2]) for k, v in cases_of(said).items()}), 900))
    return result


class Cases(dict): pass


def cases_of(out):
    # A run after the second that differs from it is told behind the two numbers.
    return {m[1] + ' ' + m[2]: m[3].split(' / ')[0] if m[3].startswith('FAILED') else m[3] for m in re.finditer(r'^=(\w+) ([bcl]) (.*)$', out, re.M)}
def answers(out): return {m.group(1): m.group(2) for m in re.finditer(r'^(F\d+\.\S+|end)( .*)?$', out, re.M) if ' round ' not in m.group(0)}


MOST_MEMORY = 5 << 30
REAL = {}  # how long each program takes without a change


def start(root, program, mutant, limit, wasm=None):
    """What the program printed, as run.sh writes it, or why it cannot count."""
    for d in ('app', 'work', 'tmp', 'home'):
        shutil.rmtree(root / d, ignore_errors=True); (root / d).mkdir()
    for j in program.jars: os.link(j, root / 'app' / Path(j).name)
    h = '/usr/lib/jvm/orivon'
    command = ['node', '--experimental-wasm-exnref', os.environ['SHIM'] + '/scripts/wasix-run.mjs', '--dir', str(root), '--cwd', '/work', '--path', h + '/bin/java', '--argv0', h + '/bin/java']
    for e in ('JAVA_HOME=' + h, 'HOME=/home', 'TMPDIR=/tmp', 'PWD=/work', 'LANG=C.UTF-8', 'TZ=UTC', f'PATH={h}/bin:/usr/bin:/bin', 'ORIVON_PREEMPT=0', f'WASMJIT_MUTANT={mutant}'): command += ['--env', e]
    command += [str(wasm or OUT / 'java.wasm'), '-Xmx512m', '-Xss1m', *program.args]
    began = time.time()
    p = subprocess.Popen(command, stdin=subprocess.DEVNULL, stdout=subprocess.PIPE, stderr=subprocess.PIPE, start_new_session=True)
    # A changed Java may take memory without end, and the machine is not its own.
    over = threading.Event()
    def watch():
        while p.poll() is None and not over.wait(0.5):
            try: pages = int(Path(f'/proc/{p.pid}/statm').read_text().split()[1])
            except (OSError, ValueError, IndexError): return
            if pages * 4096 > MOST_MEMORY: p.kill(); return
    watcher = threading.Thread(target=watch, daemon=True); watcher.start()
    try: out, err = p.communicate(timeout=limit)
    except subprocess.TimeoutExpired:
        os.killpg(p.pid, 9); p.communicate(); over.set(); return 'timeout', time.time() - began
    out = out.decode(errors='replace') + (f'[exit {p.returncode}]\n' if p.returncode else '')
    if isinstance(program.expected, Cases): got = cases_of(out); program.wrong = {k for k, v in program.expected.items() if got.get(k, '-') != v}; same = not program.wrong
    elif isinstance(program.expected, dict): got = answers(out); same = all(got.get(k, '-') == v for k, v in program.expected.items())
    else: same = out == program.expected
    if b'code the program made was refused' in err or b'wasm jit: refused module' in err: return 'invalid', time.time() - began
    if same: return 'ok', time.time() - began
    return 'answer' if p.returncode == 0 else f'exit {p.returncode}', time.time() - began


def new_root(at, wasm):
    shutil.rmtree(at, ignore_errors=True); h = at / 'usr/lib/jvm/orivon'; h.parent.mkdir(parents=True)
    subprocess.run(['cp', '-al', os.environ['JAVA_HOME_IMAGE'], str(h)], check=True); (h / 'bin').mkdir(exist_ok=True)
    (h / 'bin/java').unlink(missing_ok=True); shutil.copy(wasm, h / 'bin/java')
    helper = os.environ.get('JSPAWNHELPER')
    if helper and Path(helper).is_file(): (h / 'lib/jspawnhelper').unlink(missing_ok=True); shutil.copy(helper, h / 'lib/jspawnhelper')
    return at


def reach():
    all_programs = programs(); result = json.loads((OUT / 'reach.json').read_text()) if (OUT / 'reach.json').exists() else {}
    def one(p):
        d = OUT / 'reach' / p.name.replace('/', '-'); shutil.rmtree(d, ignore_errors=True); root = new_root(d / 'root', OUT / 'java.wasm'); how, _ = start(root, p, -1, p.limit * 2)
        hits = sorted({int(x) for x in (root / 'tmp/hits').read_text().split()}) if (root / 'tmp/hits').exists() else []
        shutil.rmtree(d, ignore_errors=True); return p.name, hits, how
    with concurrent.futures.ThreadPoolExecutor(JOBS) as pool:
        for name, hits, how in pool.map(one, [p for p in all_programs if p.name not in result]):
            print(name, how, len(hits), flush=True); result[name] = hits
            (OUT / 'reach.json').write_text(json.dumps(result))
    print(f'{len(set().union(*result.values()))} changes are run into by some program')


def noticed(root, p, mutant, limit):
    """None, or how the program ended wrongly, when it did so two times of three."""
    ways = [w for w in [start(root, p, mutant, limit)[0]] if w != 'ok']
    if ways and ways[0] != 'timeout': ways += [w for w in [start(root, p, mutant, limit)[0]] if w != 'ok']
    if len(ways) == 1 and ways[0] != 'timeout':
        # Once wrong, once right.
        if start(root, p, mutant, limit)[0] == 'ok': return None
    return ways[0] if ways else None


def plain():
    all_programs = programs(); roots = threading.local(); count = [0]; lock = threading.Lock()
    def one(job):
        p, _ = job
        if not hasattr(roots, 'at'):
            with lock: count[0] += 1; roots.at = OUT / f'root-plain-{count[0]}'
            new_root(roots.at, OUT / 'java.wasm')
        how, took = start(roots.at, p, 0, p.limit); return p.name, how, took, sorted(getattr(p, 'wrong', ()))
    with concurrent.futures.ThreadPoolExecutor(JOBS) as pool:
        for name, how, took, wrong in pool.map(one, [(p, i) for i in range(3) for p in all_programs]): print(f'{how} {name} {took:.1f} s', *wrong[:20], flush=True)
    for r in OUT.glob('root-plain-*'): shutil.rmtree(r, ignore_errors=True)


def pick(count, since):
    """An equal share of each function's changes, one at least, evenly over its lines; what is new counts twice."""
    found = json.loads((OUT / 'list.json').read_text()) if (OUT / 'list.json').exists() else everything()[0]; new = set()
    if since:
        name = SOURCES[0]; n = 0
        for l in subprocess.run(['git', '-C', HERE.parent, 'diff', '-U0', since, '--', name], check=True, stdout=subprocess.PIPE).stdout.decode().splitlines():
            m = re.match(r'@@ .* \+(\d+)', l)
            if m: n = int(m[1])
            elif l.startswith('+') and not l.startswith('+++'): new.add((name, n)); n += 1
    by = {}
    for m in found: by.setdefault((m['file'], m['function']), []).extend([m] * (2 if (m['file'], m['line']) in new else 1))
    def taken(rate): return {l[min(len(l) - 1, int((i + 0.5) * len(l) / k))]['id'] for l in by.values() for k in [max(1, round(len(l) * rate))] for i in range(k)}
    low, high = 0.0, 1.0
    for _ in range(30):
        rate = (low + high) / 2
        if len(taken(rate)) < count: low = rate
        else: high = rate
    chosen = taken(high)
    print(f'{len(chosen)} of {len(found)}, of them on new lines {sum((m["file"], m["line"]) in new for m in found if m["id"] in chosen)} of {sum((m["file"], m["line"]) in new for m in found)}; {len(by)} functions', file=sys.stderr)
    print('\n'.join(map(str, sorted(chosen))))


def run(k, n, only):
    if not (OUT / 'java.wasm').exists(): build()
    found = json.loads((OUT / 'list.json').read_text()); all_programs = programs(); roots = threading.local(); count = [0]; lock = threading.Lock()
    reach = {p: set(l) for p, l in json.loads((OUT / 'reach.json').read_text()).items()} if (OUT / 'reach.json').exists() else None
    def root():
        if not hasattr(roots, 'at'):
            with lock: count[0] += 1; roots.at = OUT / f'root-{k}-{count[0]}'
            new_root(roots.at, OUT / 'java.wasm')
        return roots.at
    with concurrent.futures.ThreadPoolExecutor(JOBS) as pool:
        # What each takes, and whether it is right without a change, is found once: real.json.
        kept = json.loads((OUT / 'real.json').read_text()) if (OUT / 'real.json').exists() else {}
        for p, (how, took) in zip(all_programs, pool.map(lambda p: kept.get(p.name) or start(root(), p, 0, p.limit), all_programs)):
            kept[p.name] = [how, took]
            # A case of tests/bytecode that is wrong without a change is left out alone.
            if how == 'answer' and isinstance(p.expected, Cases) and len(getattr(p, 'wrong', range(99))) < 40:
                print(f'without a change {p.name} differs at {" ".join(sorted(p.wrong))}: left out', flush=True); how = 'ok'
                for c in p.wrong: del p.expected[c]
            if how != 'ok': print(f'without a change {p.name} ends with {how}: it is left out', flush=True)
            else: REAL[p.name] = took
    (OUT / 'real.json').write_text(json.dumps(kept))
    # The quickest first, but those that see the most before all others.
    first = ['jit/JitCheck', 'jit/AccessCopied', 'jit/MemoryLoops', 'jit/Forms', 'jit/Edges', 'jit/Links', 'fuzz/inline', 'jit/Stays', 'jit/Answers', 'jit/Rare', 'jit/Locking', 'bytes/eager', 'bytes/late']
    good = sorted((p for p in all_programs if p.name in REAL), key=lambda p: (first.index(p.name) if p.name in first else len(first), REAL[p.name]))
    print(f'{len(good)} programs: {sum(REAL.values()):.0f} s for one after the other', flush=True)
    log = OUT / os.environ.get('MUTATE_LOG', f'result-{k}-{n}.txt'); done, tried = set(), {}; most = float(os.environ.get('MUTATE_SECONDS', '1e9'))
    for l in log.read_text().splitlines() if log.exists() else []:
        w = l.split()
        if w[0] == 'LEFT': tried.setdefault(w[1], set()).update(w[2:])
        elif w[0] != 'UNREACHED': done.add(w[1])
    def one(m):
        there = good if reach is None else [p for p in good if p.name not in reach or m['id'] in reach[p.name]]
        if not there: return f'UNREACHED {m["id"]}'
        there = [p for p in there if p.name not in tried.get(str(m['id']), ())]; spent, names = 0, []
        for p in there:
            if spent + REAL[p.name] > most: continue
            spent += REAL[p.name]; names.append(p.name); how = noticed(root(), p, m['id'], REAL[p.name] * 4 + 20)
            if how: return f'KILLED {m["id"]} {p.name} {how}'
        return f'SURVIVED {m["id"]}' if len(names) == len(there) else f'LEFT {m["id"]} {" ".join(names)}'
    wanted = [m for m in found if m['id'] % n == k and str(m['id']) not in done and (only is None or m['id'] in only)]
    # Those the fewest programs were tried on come first.
    wanted.sort(key=lambda m: len(tried.get(str(m['id']), ())))
    with concurrent.futures.ThreadPoolExecutor(JOBS) as pool, log.open('a') as out:
        for line in (f.result() for f in concurrent.futures.as_completed([pool.submit(one, m) for m in wanted])):
            print(line, flush=True); out.write(line + '\n'); out.flush()
    said = f'shard {k} of {n}: ' + status(log, [m['id'] for m in found if m['id'] % n == k and (only is None or m['id'] in only)])
    print(said, flush=True); log.with_suffix('.done').write_text(said + '\n')
    for r in OUT.glob(f'root-{k}-*'): shutil.rmtree(r, ignore_errors=True)


def ranges(ids):
    out = []
    for i in sorted(ids):
        if out and i == out[-1][1] + 1: out[-1][1] = i
        else: out.append([i, i])
    return ' '.join(str(a) if a == b else f'{a}-{b}' for a, b in out) or 'none'


def status(log, wanted):
    """Which of a shard's changes have an answer, as `run` takes them, and which have none yet."""
    words = [l.split() for l in log.read_text().splitlines()] if log.exists() else []
    done = {int(w[1]) for w in words if w[0] != 'LEFT'} & set(wanted)
    return f'{len(done)} of {len(wanted)} done ({ranges(done)}), not yet: {ranges(set(wanted) - done)}'


def table():
    found = {m['id']: m for m in json.loads((OUT / 'list.json').read_text())}; result = {}
    for f in OUT.glob('result-*.txt'):
        for l in f.read_text().splitlines():
            w = l.split()
            if w[0] != 'LEFT' or int(w[1]) not in result: result[int(w[1])] = w
    by = {}
    for i, m in found.items():
        c = by.setdefault(m['function'], [0, 0, 0, 0]); r = result.get(i, ['NOT RUN'])[0]
        c[{'KILLED': 0, 'SURVIVED': 1, 'UNREACHED': 2}.get(r, 3)] += 1
    print(f'{"function":28} noticed survived unreached not-run')
    for f, c in by.items(): print(f'{f:28} {c[0]:7} {c[1]:8} {c[2]:9} {c[3]:7}')
    total = [sum(c[i] for c in by.values()) for i in range(4)]; print(f'{"all":28} {total[0]:7} {total[1]:8} {total[2]:9} {total[3]:7}')
    for i, w in sorted(result.items()):
        if w[0] != 'KILLED': m = found[i]; print(f'{w[0]} {i} {Path(m["file"]).name}:{m["line"]} {m["function"]} [{m["kind"]}] {m["was"]} => {m["now"] or "(left out)"}')


def main():
    what = sys.argv[1] if len(sys.argv) > 1 else ''
    if what == 'list':
        for m in everything()[0]: print(f'{m["id"]} {Path(m["file"]).name}:{m["line"]} {m["function"]} [{m["kind"]}] {m["was"]} => {m["now"] or "(left out)"}')
    elif what == 'build': build()
    elif what == 'table': table()
    elif what == 'reach': reach()
    elif what == 'plain': plain()
    elif what == 'pick' and len(sys.argv) >= 3: pick(int(sys.argv[2]), sys.argv[3] if len(sys.argv) > 3 else '')
    elif what == 'run' and len(sys.argv) >= 4:
        only = None
        if len(sys.argv) > 4:
            only = set()
            for w in [w for a in sys.argv[4:] for w in (Path(a[1:]).read_text().split() if a.startswith('@') else [a])]: a, _, b = w.partition('-'); only.update(range(int(a), int(b or a) + 1))
        run(int(sys.argv[2]), int(sys.argv[3]), only)
    else: sys.exit(__doc__)


main()
