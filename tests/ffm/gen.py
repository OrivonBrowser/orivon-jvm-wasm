#!/usr/bin/env python3
# gen.py: writes Shapes<k>.java and Shapes<k>.native/shapes.c (generated, not committed): structs and unions passed and returned by
# value through java.lang.foreign, both ways (downcalls and upcalls), of every sequence of up to three members of 300 random
# shapes up to 64 bytes, with nested structs and arrays, and of 155 with unions: of one member, of several, in structs, in arrays, in each other.
#   python3 tests/ffm/gen.py && tests/run.sh --record ffm && JAVA_WASM=java-pic.wasm tests/run.sh ffm
import os, itertools, random
here = os.path.dirname(os.path.abspath(__file__))
P = {'b': ('signed char', 'JAVA_BYTE', 1, 'byte'), 's': ('short', 'JAVA_SHORT', 2, 'short'), 'i': ('int', 'JAVA_INT', 4, 'int'),
     'l': ('long long', 'JAVA_LONG', 8, 'long'), 'f': ('float', 'JAVA_FLOAT', 4, 'float'), 'd': ('double', 'JAVA_DOUBLE', 8, 'double')}
rnd = random.Random(27)

# A type is a letter, or ('S', [members]), ('U', [members]), ('A', type, count).
def size_align(t):
    if isinstance(t, str): return P[t][2], P[t][2]
    if t[0] == 'A':
        s, a = size_align(t[1]); return s * t[2], a
    off, al = 0, 1
    for m in t[1]:
        s, a = size_align(m); al = max(al, a)
        off = max(off, s) if t[0] == 'U' else (off + a - 1) // a * a + s
    return (off + al - 1) // al * al, al

def rand_type(depth, room):
    k = rnd.random()
    if depth < 2 and k < 0.12: return ('S', [rand_type(depth + 1, room // 2) for _ in range(rnd.randint(1, 3))])
    if depth < 2 and k < 0.20: return ('A', rand_type(depth + 1, room // 3), rnd.randint(1, 4))
    return rnd.choice('bsilfd')

shapes = [('S', list(c)) for n in (1, 2, 3) for c in itertools.product('bsilfd', repeat=n)]
# The homogeneous ones an ABI treats apart, and a lone member wrapped twice.
shapes += [('S', [('A', c, n)]) for c in 'bsilfd' for n in (1, 2, 4, 8) if P[c][2] * n <= 64]
shapes += [('S', [('S', [('S', [c])])]) for c in 'bsilfd']
while len(shapes) < 620:
    t = ('S', [rand_type(0, 8) for _ in range(rnd.randint(1, 8))])
    if 0 < size_align(t)[0] <= 64: shapes.append(t)

def with_unions():
    out = [('U', [c]) for c in 'bsilfd'] + [('U', list(c)) for c in itertools.permutations('bsilfd', 2)] + [('U', [c, c]) for c in 'bsilfd']
    out += [('S', [('U', [c])]) for c in 'bsilfd'] + [('U', [('S', [c])]) for c in 'bsilfd'] + [('U', [('U', [c])]) for c in 'bsilfd']
    out += [('U', [('S', ['i', 'f'])]), ('U', [('A', 'i', 1)]), ('U', [('A', 'd', 2)]), ('U', [('A', 'b', 5), 'i']), ('U', [('A', 'b', 9), 'l']), ('U', [('S', ['d', 'b']), ('A', 'b', 24)]),
            ('S', ['b', ('U', ['i', 'd']), 's']), ('S', [('A', ('U', ['i', 'f']), 3), 'b']), ('S', [('U', ['l', 'd']), ('U', ['b'])]), ('U', [('S', [('U', ['i', 'f']), 's']), 'l'])]
    def some(depth, room):
        k = rnd.random()
        if depth < 3 and k < (1 if depth == 0 else 0.25): return ('U', [some(depth + 1, room // 2) for _ in range(rnd.randint(1, 4))])
        if depth < 3 and k < 0.45: return ('S', [some(depth + 1, room // 2) for _ in range(rnd.randint(1, 3))])
        if depth < 3 and k < 0.55: return ('A', some(depth + 1, room // 3), rnd.randint(1, 4))
        return rnd.choice('bsilfd')
    while len(out) < 155:
        t = some(0, 8)
        if rnd.random() < 0.4: t = ('S', [rnd.choice('bsilfd'), t, rnd.choice('bsilfd')][rnd.randint(0, 1):])
        if size_align(t)[0] <= 64: out.append(t)
    return out
shapes += with_unions()

def leaves(t, path):
    """(C path, Java offset, kind) of each scalar; of a union the scalars of its largest member alone."""
    if isinstance(t, str): return [(path, 0, t)]
    if t[0] == 'A':
        s = size_align(t[1])[0]
        return [(p, o + k * s, c) for k in range(t[2]) for p, o, c in leaves(t[1], f'{path}[{k}]')]
    out, off = [], 0
    largest = max(range(len(t[1])), key=lambda n: size_align(t[1][n])[0])
    for n, m in enumerate(t[1]):
        s, a = size_align(m)
        off = 0 if t[0] == 'U' else (off + a - 1) // a * a
        if t[0] == 'S' or n == largest: out += [(p, o + off, c) for p, o, c in leaves(m, f'{path}.m{n}')]
        off += s
    return out

def cdecl(t, name, tag, defs):
    if isinstance(t, str): return f'{P[t][0]} {name}'
    if t[0] == 'A': return cdecl(t[1], f'{name}[{t[2]}]', tag, defs)
    inner = ' '.join(cdecl(m, f'm{n}', f'{tag}_{n}', defs) + ';' for n, m in enumerate(t[1]))
    return f'{"union" if t[0] == "U" else "struct"} {{ {inner} }} {name}'

def jlayout(t):
    if isinstance(t, str): return P[t][1]
    if t[0] == 'A': return f'MemoryLayout.sequenceLayout({t[2]}, {jlayout(t[1])})'
    parts, off = [], 0
    for m in t[1]:
        s, a = size_align(m)
        if t[0] == 'S':
            pad = (off + a - 1) // a * a - off
            if pad: parts.append(f'MemoryLayout.paddingLayout({pad})'); off += pad
            off += s
        parts.append(jlayout(m))
    size = size_align(t)[0]
    if t[0] == 'U' and size > max(size_align(m)[0] for m in t[1]): parts.append(f'MemoryLayout.paddingLayout({size})')
    if t[0] == 'S' and size > off: parts.append(f'MemoryLayout.paddingLayout({size - off})')
    if t[0] == 'U': return f'MemoryLayout.unionLayout({", ".join(parts)})'
    return f'MemoryLayout.structLayout({", ".join(parts)})'

PER = 155
for k in range(len(shapes) // PER):
    part = shapes[k * PER:(k + 1) * PER]
    cls = f'Shapes{k}'
    c = ['/* Generated by ../gen.py. */', '#include <string.h>', '#include <stdarg.h>']
    lines = []
    for n, t in enumerate(part):
        T = f'T{n}'
        c.append(f'typedef {cdecl(t, T, T, [])};')
        ls = leaves(t, 'v')
        bump = ' '.join(f'{p} = ({P[x][0]})({p} + by + {j});' for j, (p, o, x) in enumerate(ls))
        bump = bump.replace('v.', 'v.')
        total = ' '.join(f'h = h * 31 + (long long)({p} * 4);' for p, o, x in ls)
        c.append(f'{T} echo{n}(int before, {T} v, double after) {{ int by = before + (int)after; {bump} return v; }}')
        c.append(f'long long sum{n}({T} v, {T} w, int i) {{ long long h = i; {total} {total.replace("v.", "w.")} return h; }}')
        c.append(f'long long up{n}({T} (*f)(int, {T}, double), long long (*g)({T}, {T}, int), {T} v) {{ {T} r = f(5, v, 2.0); return g(r, v, 9); }}')
        offs = ', '.join(str(o) for _, o, _ in ls)
        kinds = ''.join(x for _, _, x in ls)
        lines.append(f'        shape({n}, {jlayout(t)}, "{kinds}", new int[] {{{offs}}});')
    groups = '\n'.join(f'    static void part{j}(Arena a) throws Throwable {{\n' + '\n'.join(lines[j:j + 25]) + '\n    }' for j in range(0, len(lines), 25))
    groups = groups.replace('        shape(', '        shape(a, ')
    calls = ' '.join(f'part{j}(a);' for j in range(0, len(lines), 25))
    src = f'''// Generated by gen.py. Structs by value, down and up.
// native: libshapes{k}.so shapes.c
// release: 25
// vm: -Xss2m
// timeout: 200
import java.lang.foreign.*;
import java.lang.invoke.*;
import static java.lang.foreign.ValueLayout.*;

public class {cls} {{
    static final Linker L = Linker.nativeLinker();
    static SymbolLookup lib;
    static String kinds;
    static int[] offs;
    static MemoryLayout layout;
    static int rounds;

    static long read(MemorySegment s, int j) {{
        long o = offs[j];
        switch (kinds.charAt(j)) {{
        case 'b': return s.get(JAVA_BYTE, o) * 4L;
        case 's': return s.get(JAVA_SHORT_UNALIGNED, o) * 4L;
        case 'i': return s.get(JAVA_INT_UNALIGNED, o) * 4L;
        case 'l': return s.get(JAVA_LONG_UNALIGNED, o) * 4;
        case 'f': return (long) (s.get(JAVA_FLOAT_UNALIGNED, o) * 4);
        default: return (long) (s.get(JAVA_DOUBLE_UNALIGNED, o) * 4);
        }}
    }}
    static void write(MemorySegment s, int j, long v) {{
        long o = offs[j];
        switch (kinds.charAt(j)) {{
        case 'b' -> s.set(JAVA_BYTE, o, (byte) v);
        case 's' -> s.set(JAVA_SHORT_UNALIGNED, o, (short) v);
        case 'i' -> s.set(JAVA_INT_UNALIGNED, o, (int) v);
        case 'l' -> s.set(JAVA_LONG_UNALIGNED, o, v * 0x100000001L);
        case 'f' -> s.set(JAVA_FLOAT_UNALIGNED, o, v + 0.25f);
        default -> s.set(JAVA_DOUBLE_UNALIGNED, o, v + 0.5);
        }}
    }}
    static long hash(MemorySegment s, long h) {{
        for (int j = 0; j < offs.length; j++) h = h * 31 + read(s, j);
        return h;
    }}
    public static MemorySegment callback(int before, MemorySegment v, double after) {{
        MemorySegment r = Arena.ofAuto().allocate(layout);
        r.copyFrom(v);
        for (int j = 0; j < offs.length; j++) write(r, j, read(r, j) / 4 + before + (long) after + j);
        return r;
    }}
    public static long total(MemorySegment v, MemorySegment w, int i) {{
        return hash(w, hash(v, i));
    }}
    static void shape(Arena arena, int n, MemoryLayout l, String k, int[] o) throws Throwable {{
        layout = l; kinds = k; offs = o;
        MethodHandle echo = L.downcallHandle(lib.find("echo" + n).orElseThrow(), FunctionDescriptor.of(l, JAVA_INT, l, JAVA_DOUBLE));
        MethodHandle sum = L.downcallHandle(lib.find("sum" + n).orElseThrow(), FunctionDescriptor.of(JAVA_LONG, l, l, JAVA_INT));
        MethodHandle up = L.downcallHandle(lib.find("up" + n).orElseThrow(), FunctionDescriptor.of(JAVA_LONG, ADDRESS, ADDRESS, l));
        MethodHandles.Lookup me = MethodHandles.lookup();
        MemorySegment f = L.upcallStub(me.findStatic({cls}.class, "callback", MethodType.methodType(MemorySegment.class, int.class, MemorySegment.class, double.class)), FunctionDescriptor.of(l, JAVA_INT, l, JAVA_DOUBLE), arena);
        MemorySegment g = L.upcallStub(me.findStatic({cls}.class, "total", MethodType.methodType(long.class, MemorySegment.class, MemorySegment.class, int.class)), FunctionDescriptor.of(JAVA_LONG, l, l, JAVA_INT), arena);
        MemorySegment v = arena.allocate(l);
        for (int j = 0; j < o.length; j++) write(v, j, n + j * 3 - 40);
        long h = 0;
        for (int r = 0; r < rounds; r++) {{
            MemorySegment e = (MemorySegment) echo.invoke((SegmentAllocator) arena, r & 7, v, 3.0);
            h = hash(e, h);
            h = h * 31 + (long) sum.invoke(e, v, r);
            h = h * 31 + (long) up.invoke(f, g, v);
        }}
        System.out.println(n + " " + l.byteSize() + " " + k + " " + h);
    }}
{groups}
    public static void main(String[] args) throws Throwable {{
        System.loadLibrary("shapes{k}");
        lib = SymbolLookup.loaderLookup();
        rounds = args.length > 0 ? Integer.parseInt(args[0]) : 30;
        try (Arena a = Arena.ofConfined()) {{ {calls} }}
    }}
}}
'''
    open(os.path.join(here, f'{cls}.java'), 'w').write(src)
    os.makedirs(os.path.join(here, f'{cls}.native'), exist_ok=True)
    open(os.path.join(here, f'{cls}.native', 'shapes.c'), 'w').write('\n'.join(c) + '\n')
print(len(shapes), 'shapes')
