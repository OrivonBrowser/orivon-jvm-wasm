#!/usr/bin/env python3
# gen.py <outdir>: writes Main.java, which calls every method of jdk.internal.misc.Unsafe (or, with --sun, of sun.misc.Unsafe)
# on an array, a field, a static field and memory off the heap, cold and hot. The list of methods is what the desktop JDK has.
# run.sh builds and runs it.
import subprocess, sys, os, re
sun = '--sun' in sys.argv
out = [a for a in sys.argv[1:] if not a.startswith('--')][0]
javap = os.path.join(os.environ['DESKTOP_JAVA'], 'bin', 'javap')
cls = 'sun.misc.Unsafe' if sun else 'jdk.internal.misc.Unsafe'
text = subprocess.run([javap, '--module', 'jdk.unsupported' if sun else 'java.base', cls], capture_output=True, text=True, check=True).stdout
methods = []
for line in text.splitlines():
    m = re.match(r'\s*public (?:static |final |native |synchronized )*(?:<[^>]*> )?([\w.$\[\]<>?, ]+?) (\w+)\((.*)\)', line)
    if m: methods.append((m.group(1).split('.')[-1], m.group(2), [p.strip().split('.')[-1] for p in m.group(3).split(',') if p.strip()]))

KIND = {'boolean': 'Boolean', 'byte': 'Byte', 'char': 'Char', 'short': 'Short', 'int': 'Int', 'long': 'Long', 'float': 'Float', 'double': 'Double', 'Object': 'Reference'}
WIDTH = {'boolean': 1, 'byte': 1, 'char': 2, 'short': 2, 'int': 4, 'long': 8, 'float': 4, 'double': 8, 'Object': 4}
PUT = 'putObject' if sun else 'putReference'
GET = 'getObject' if sun else 'getReference'
def val(t, k):
    s = f'(i * {k * 2 + 3} + {k})'
    return {'boolean': f'({s} & 2) != 0', 'byte': f'(byte) ({s} * 77)', 'char': f'(char) ({s} * 2999)', 'short': f'(short) ({s} * -1009)', 'int': f'{s} * 0x0101F1F1',
            'long': f'{s} * -0x0102030405060708L', 'float': f'{s} * -0.625f', 'double': f'{s} * 1.0000001e8', 'Object': f'REF[{s} & 7]'}[t]
def bits(t, e):
    return {'boolean': f'({e} ? 1 : 2)', 'float': f'Float.floatToRawIntBits({e})', 'double': f'Double.doubleToRawLongBits({e})', 'Object': f'String.valueOf({e}).hashCode()'}.get(t, f'(long) {e}')

def type_of(name, ret, params):
    for t, k in KIND.items():
        if re.search(k + r'(?![a-z])', name) or (sun and t == 'Object' and 'Object' in name and name != 'objectFieldOffset'): return t
    if 'Address' in name: return 'address'
    return None

tests = []  # (label, body)
skipped = []
for ret, name, params in methods:
    if name in ('objectFieldOffset', 'staticFieldOffset', 'staticFieldBase'): skipped.append(name); continue
    t = type_of(name, ret, params)
    accessor = t is not None and re.match(r'(get|put|compareAnd|weakCompareAnd)', name) is not None
    if not accessor: skipped.append(name); continue
    if t == 'address':
        if params == ['long']: tests.append((name, f'long a = OFF + 8; U.putAddress(a, i * 16 + 8); return U.getAddress(a);'))
        elif params == ['Object', 'long']: tests.append((name, f'long a = OFF + 16; U.putAddress(null, a, i * 16 + 8); return U.getAddress(null, a);'))
        continue
    unaligned = name.endswith('Unaligned')
    offheap_only = len(params) > 0 and params[0] == 'long'
    w = WIDTH[t]
    if offheap_only:
        a = f'OFF + 24'
        if name.startswith('get'): tests.append((name + '(long)', f'U.put{KIND[t]}({a}, {val(t, 1)}); return {bits(t, f"U.{name}({a})")};'))
        else: tests.append((name + '(long)', f'U.{name}({a}, {val(t, 1)}); return {bits(t, f"U.get{KIND[t]}({a})")};'))
        continue
    places = ['array', 'field', 'static'] + ([] if t == 'Object' else ['offheap', 'bytes'])
    plain_get = (GET if t == 'Object' else 'get' + KIND[t])
    plain_put = (PUT if t == 'Object' else 'put' + KIND[t])
    for place in places:
        if unaligned and place in ('field', 'static'): continue
        if place == 'array': base, off = f'a{KIND[t]}', f'slot(a{KIND[t]}.getClass(), 3)'
        elif place == 'field': base, off = 'H', f'F_{KIND[t]}'
        elif place == 'static': base, off = 'SB', f'S_{KIND[t]}'
        elif place == 'offheap': base, off = 'null', f'(OFF + 32)'
        else: base, off = 'aByte', f'slot(byte[].class, 16)'
        if place == 'bytes' and (t == 'Object'): continue
        if unaligned: off = f'({off} + (i % {w}))' if place in ('bytes', 'offheap') else f'({off} + (i % 2) * {w})'
        reset = f'U.{plain_put}({base}, {off}, {val(t, 0)});' if not unaligned else f'U.putByte({base}, {off}, (byte) i);'
        args, extra = [base, off], []
        rest = params[2:]
        endian = unaligned and rest and rest[-1] == 'boolean' and len(rest) == (2 if name.startswith('put') else 1)
        if endian: rest = rest[:-1]
        if name.startswith('compareAnd') or name.startswith('weakCompareAnd'):
            # The first expected value fits, the second does not.
            found = val(t, 0)
            calls = []
            for n, (expected, new) in enumerate(((found, val(t, 1)), (found, val(t, 2)))):
                weak = name.startswith('weak')
                call = f'U.{name}({base}, {off}, {expected}, {new})'
                if weak and n == 0: calls.append(f'{{ boolean ok = false; for (int q = 0; q < 1000 && !ok; q++) ok = {call}; h = h * 31 + (ok ? 1 : 2); }}')
                else: calls.append(f'h = h * 31 + {bits(ret, call)};')
            body = f'{reset} long h = 0; {" ".join(calls)} return h * 31 + {bits(t, f"U.{plain_get}({base}, {off})")};'
        elif name.startswith('getAnd'):
            call = f'U.{name}({base}, {off}, {val(t, 1)})'
            body = f'{reset} long h = {bits(t, call)}; h = h * 31 + {bits(t, call.replace(val(t, 1), val(t, 2)))}; return h * 31 + {bits(t, f"U.{plain_get}({base}, {off})")};'
        elif name.startswith('get'):
            call = f'U.{name}({base}, {off}{", i % 3 == 0" if endian else ""})'
            if unaligned: body = f'for (int q = 0; q < 12; q++) U.putByte({base}, {off} + q - (i % 2), (byte) (i * 31 + q * 17)); return {bits(t, call)};'
            else: body = f'{reset} return {bits(t, call)};'
        else:
            call = f'U.{name}({base}, {off}, {val(t, 1)}{", i % 3 == 0" if endian else ""});'
            if unaligned: body = f'for (int q = 0; q < 12; q++) U.putByte({base}, {off} + q, (byte) 0); {call} long h = 0; for (int q = 0; q < 12; q++) h = h * 31 + U.getByte({base}, {off} + q); return h;'
            else: body = f'{reset} {call} return {bits(t, f"U.{plain_get}({base}, {off})")};'
        tests.append((f'{name} {place}', body))

special = open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'special-sun.java.in' if sun else 'special.java.in')).read()
fields = ' '.join(f'{t} f{k}; static {t} s{k};' for t, k in KIND.items())
arrays = ' '.join(f'static final {t}[] a{k} = new {t}[64];' for t, k in KIND.items())
def offsets(prefix, how):
    return '\n'.join(f'    static final long {prefix}_{k} = {how(k, prefix.lower())};' for k in KIND.values())
if sun:
    fo = offsets('F', lambda k, p: f'U.objectFieldOffset(field("f{k}"))'); so = offsets('S', lambda k, p: f'U.staticFieldOffset(field("s{k}"))')
else:
    fo = offsets('F', lambda k, p: f'U.objectFieldOffset(Holder.class, "f{k}")'); so = offsets('S', lambda k, p: f'U.staticFieldOffset(field("s{k}"))')
chunks = [tests[a:a + 20] for a in range(0, len(tests), 20)]
def chunk_code(n, c):
    ms = '\n'.join(f'    static long t{n}_{j}(int i) {{ {body} }}' for j, (_, body) in enumerate(c))
    names = ', '.join(f'"{label}"' for label, _ in c)
    sw = ' '.join(f'case {j} -> t{n}_{j}(i);' for j in range(len(c)))
    return f'''{ms}
    static long call{n}(int j, int i) {{ return switch (j) {{ {sw} default -> 0; }}; }}
    static final String[] N{n} = {{{names}}};'''
code = '\n'.join(chunk_code(n, c) for n, c in enumerate(chunks))
drive = ' '.join(f'drive(N{n}, Main::call{n});' for n in range(len(chunks)))
get_u = 'static final sun.misc.Unsafe U; static { try { java.lang.reflect.Field f = sun.misc.Unsafe.class.getDeclaredField("theUnsafe"); f.setAccessible(true); U = (sun.misc.Unsafe) f.get(null); } catch (Exception e) { throw new Error(e); } }' if sun else 'static final jdk.internal.misc.Unsafe U = jdk.internal.misc.Unsafe.getUnsafe();'
src = f'''// Generated by gen.py.
import java.lang.reflect.*;
import java.nio.ByteOrder;

public class Main {{
    {get_u}
    static final class Holder {{ {fields} }}
    static java.lang.reflect.Field field(String n) {{ try {{ return Holder.class.getDeclaredField(n); }} catch (Exception e) {{ throw new Error(e); }} }}
{fo}
{so}
    static final Holder H = new Holder();
    static final Object SB = U.staticFieldBase(field("sInt"));
    static final Object[] REF = {{"a", "b", null, "d", "eeee", "f", "g", "h"}};
    static final long OFF = U.allocateMemory(256);
    {arrays}
    /** An offset in an array of at least n slots of eight bytes, which lies on a multiple of eight from the object's start. */
    static long slot(Class<?> c, int n) {{ return ((U.arrayBaseOffset(c) + 7) & ~7L) + (c == Object[].class ? n * (long) U.arrayIndexScale(c) : n * 8L); }}
    interface Call {{ long at(int j, int i); }}
    static void drive(String[] names, Call call) {{
        for (int j = 0; j < names.length; j++) {{
            long cold = call.at(j, 1), h = 0;
            for (int i = 0; i < 3000; i++) h = h * 31 + call.at(j, i);
            long warm = call.at(j, 1);
            System.out.println(names[j] + " " + cold + " " + h + (warm == cold ? "" : " CHANGED " + warm));
        }}
    }}
{code}
{special}
    public static void main(String[] args) throws Throwable {{
        {drive}
        special();
        System.out.println("tests {len(tests)}");
    }}
}}
'''
open(os.path.join(out, 'Main.java'), 'w').write(src)
print(len(methods), 'methods,', len(tests), 'generated tests; by hand:', ' '.join(sorted(set(skipped))), file=sys.stderr)
