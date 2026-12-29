#!/usr/bin/env python3
# gen-table.py: writes JniTable.java and JniTable.native/jnitable.c, which call every function of the JNI table (jni.h) once and
# 100,000 times. The C side marks each function of the table it calls, and the program ends with the ones it never called.
import os
here = os.path.dirname(os.path.abspath(__file__))

J = ['Object', 'boolean', 'byte', 'char', 'short', 'int', 'long', 'float', 'double', 'void']
def cname(t): return 'jobject' if t == 'Object' else 'void' if t == 'void' else 'j' + t
def Tn(t): return t[0].upper() + t[1:]
SIG = {'Object': 'Ljava/lang/Object;', 'boolean': 'Z', 'byte': 'B', 'char': 'C', 'short': 'S', 'int': 'I', 'long': 'J', 'float': 'F', 'double': 'D', 'void': 'V'}
ARGSIG = 'IJFDZBCSLjava/lang/String;'
# The value of a returned T, as a long that shows every bit of it.
def bits(t, v):
    if t == 'Object': return f'str_hash(env, (jstring)({v}))'
    if t == 'float': return f'float_bits({v})'
    if t == 'double': return f'double_bits({v})'
    return f'(jlong)({v})'
# An expression in Java of type T made of the long m.
JMAKE = {'Object': '"r" + m', 'boolean': '(m & 1) != 0', 'byte': '(byte) m', 'char': '(char) m', 'short': '(short) m', 'int': '(int) m', 'long': 'm * 0x9E3779B97F4A7C15L', 'float': '(float) m / 3', 'double': '(double) m / 7'}

c = []
java = []
items = []  # (name, java expression of i, count)
def native(name, cbody, jparams='int i', cparams='jint i', jret='long', cret='jlong'):
    java.append(f'    static native {jret} {name}({jparams});')
    c.append(f'JNIEXPORT {cret} JNICALL Java_JniTable_{name}(JNIEnv *env, jclass cls, {cparams}) {{\n{cbody}\n}}')
def item(name, expr, count=100000):
    items.append((name, expr, count))

# --- calls -----------------------------------------------------------------------------------------------------------------
methods = []
for t in J:
    for who, body_tag in (('v', 1), ('s', 3)):
        st = 'static ' if who == 's' else ''
        ret = 'void' if t == 'void' else 'Object' if t == 'Object' else t
        mix = f'long m = mix(a, b, c, d, z, by, ch, sh, s) * {body_tag};'
        out = 'sink = m;' if t == 'void' else f'return {JMAKE[t]};'
        methods.append(f'        {st}{ret} {who}{Tn(t)}(int a, long b, float c, double d, boolean z, byte by, char ch, short sh, String s) {{ {mix} {out} }}')
subs = []
for t in J:
    ret = 'void' if t == 'void' else 'Object' if t == 'Object' else t
    mix = 'long m = mix(a, b, c, d, z, by, ch, sh, s) * 2;'
    out = 'sink = m;' if t == 'void' else f'return {JMAKE[t]};'
    subs.append(f'        @Override {ret} v{Tn(t)}(int a, long b, float c, double d, boolean z, byte by, char ch, short sh, String s) {{ {mix} {out} }}')

CARGS = '(jint)i, (jlong)i * 0x100000001LL, (jfloat)(i * 0.5f), (jdouble)(i * 0.25), (jboolean)(i & 1), (jbyte)i, (jchar)i, (jshort)(i * 3), s'
for kind, prefix, who in (('virtual', 'Call', 'v'), ('nonvirtual', 'CallNonvirtual', 'v'), ('static', 'CallStatic', 's')):
    for t in J:
        for form in ('', 'V', 'A'):
            fn = f'{prefix}{Tn(t)}Method{form}'
            name = f'call{fn}'
            get = 'GetStaticMethodID' if kind == 'static' else 'GetMethodID'
            klass = 'subClass' if kind == 'virtual' else 'baseClass'
            target = 'baseClass' if kind == 'static' else 'target' if kind == 'virtual' else 'target, baseClass'
            lines = [f'    static jmethodID id;', f'    if (!id) id = F({get})(env, baseClass, "{who}{Tn(t)}", "({ARGSIG}){SIG[t]}");',
                     '    jstring s = F(NewStringUTF)(env, "x\\xc3\\xa9");']
            assign = '' if t == 'void' else f'{cname(t)} r = '
            if form == '':
                lines.append(f'    {assign}F({fn})(env, {target}, id, {CARGS});')
            elif form == 'V':
                lines.append(f'    {assign}v_{fn}(env, {target}, id, {CARGS});')
                rt = cname(t)
                ps = 'JNIEnv *env, ' + ('jclass k' if kind == 'static' else 'jobject o' if kind == 'virtual' else 'jobject o, jclass k')
                pa = 'k' if kind == 'static' else 'o' if kind == 'virtual' else 'o, k'
                r1 = '' if t == 'void' else f'{rt} r = '
                c.append(f'static {rt} v_{fn}({ps}, jmethodID id, ...) {{ va_list ap; va_start(ap, id); {r1}F({fn})(env, {pa}, id, ap); va_end(ap); {"return r;" if t != "void" else ""} }}')
            else:
                lines.append('    jvalue a[9]; a[0].i = i; a[1].j = (jlong)i * 0x100000001LL; a[2].f = i * 0.5f; a[3].d = i * 0.25; a[4].z = i & 1; a[5].b = (jbyte)i; a[6].c = (jchar)i; a[7].s = (jshort)(i * 3); a[8].l = s;')
                lines.append(f'    {assign}F({fn})(env, {target}, id, a);')
            lines.append('    F(ExceptionCheck)(env);')
            lines.append('    return sink_of(env);' if t == 'void' else f'    return {bits(t, "r")};')
            native(name, '\n'.join(lines))
            item(fn, f'{name}(i)')
            # An exception of the called method is left pending and seen.
for t in J:
    pass

# --- fields ----------------------------------------------------------------------------------------------------------------
F9 = ['Object', 'boolean', 'byte', 'char', 'short', 'int', 'long', 'float', 'double']
fields = []
CMAKE = {'Object': 'F(NewStringUTF)(env, i & 1 ? "odd" : "even")', 'boolean': '(jboolean)(i & 1)', 'byte': '(jbyte)(i * 7)', 'char': '(jchar)(i * 11)', 'short': '(jshort)(i * 13)', 'int': 'i * -17', 'long': '(jlong)i * -0x300000007LL', 'float': '(jfloat)(i / -3.0f)', 'double': 'i / -7.0'}
for t in F9:
    jt = 'Object' if t == 'Object' else t
    fields.append(f'        {jt} f{Tn(t)}; static {jt} s{Tn(t)};')
    for st in ('', 'Static'):
        obj = 'baseClass' if st else 'target'
        nm = ('s' if st else 'f') + Tn(t)
        get = 'GetStaticFieldID' if st else 'GetFieldID'
        body = f'''    static jfieldID id;
    if (!id) id = F({get})(env, baseClass, "{nm}", "{SIG[t]}");
    F(Set{st}{Tn(t)}Field)(env, {obj}, id, {CMAKE[t]});
    {cname(t)} r = F(Get{st}{Tn(t)}Field)(env, {obj}, id);
    return {bits(t, 'r')};'''
        native(f'field{st}{Tn(t)}', body)
        item(f'Set/Get{st}{Tn(t)}Field', f'field{st}{Tn(t)}(i)')

# --- arrays ----------------------------------------------------------------------------------------------------------------
P = F9[1:]
for t in P:
    T = Tn(t); ct = cname(t)
    body = f'''    jsize n = 1 + i % 37;
    {ct}Array a = F(New{T}Array)(env, n);
    {ct} buf[40], back[40];
    for (jsize k = 0; k < n; k++) buf[k] = ({ct})({"(i + k * 3) & 1" if t == "boolean" else "i + k * 3"});
    F(Set{T}ArrayRegion)(env, a, 0, n, buf);
    jboolean copy = 9;
    {ct} *e = F(Get{T}ArrayElements)(env, a, &copy);
    jlong h = F(GetArrayLength)(env, a);
    for (jsize k = 0; k < n; k++) h = h * 31 + (jlong)e[k];
    e[0] = ({ct})1;
    F(Release{T}ArrayElements)(env, a, e, JNI_COMMIT);
    F(Get{T}ArrayRegion)(env, a, 0, 1, back); h = h * 31 + (jlong)back[0];
    e[0] = ({ct})0;
    F(Release{T}ArrayElements)(env, a, e, 0);
    F(Get{T}ArrayRegion)(env, a, 0, n, back); for (jsize k = 0; k < n; k++) h = h * 31 + (jlong)back[k];
    e = F(Get{T}ArrayElements)(env, a, NULL);
    F(Release{T}ArrayElements)(env, a, e, JNI_ABORT);
    F(Get{T}ArrayRegion)(env, a, n, 1, back);
    if (F(ExceptionCheck)(env)) {{ F(ExceptionClear)(env); h = h * 31 + 1; }}
    F(Set{T}ArrayRegion)(env, a, -1, 1, back);
    if (F(ExceptionCheck)(env)) {{ F(ExceptionClear)(env); h = h * 31 + 2; }}
    F(DeleteLocalRef)(env, a);
    return h;'''
    native(f'arr{T}', body)
    item(f'{T}Array: New, Elements (COMMIT, 0, ABORT), Region', f'arr{T}(i)', 100000)
    # Arrays made by Java, held while collections run.
    jbody = f'''    jsize n = F(GetArrayLength)(env, a);
    jboolean copy;
    {ct} *e = (i & 1) ? F(GetPrimitiveArrayCritical)(env, a, &copy) : F(Get{T}ArrayElements)(env, a, &copy);
    jlong h = 0;
    for (jsize k = 0; k < n; k++) {{ h = h * 31 + (jlong)e[k]; e[k] = ({ct})((jlong)e[k] ^ {1 if t == 'boolean' else 5}); }}
    if (i & 1) R(ReleasePrimitiveArrayCritical)(env, a, e, 0); else F(Release{T}ArrayElements)(env, a, e, 0);
    return h;'''
    native(f'held{T}', jbody, f'int i, {t}[] a', f'jint i, {ct}Array a')
    item(f'{T}Array of Java: elements and critical', f'held{T}(i, ja_{t})', 20000)

# --- the rest, by hand -----------------------------------------------------------------------------------------------------
rest_c = open(os.path.join(here, 'JniTable.native', 'rest.c.in')).read()
rest_j = open(os.path.join(here, 'JniTable.native', 'rest.java.in')).read()

fnames = []
import re
for line in open(os.path.join(os.environ.get('DESKTOP_JAVA', ''), 'include', 'jni.h')):
    m = re.search(r'\(JNICALL \*(\w+)\)', line)
    if m: fnames.append(m.group(1))
    if line.startswith('struct JNIInvokeInterface_ {'): break

head = '''/* Generated by ../gen-table.py. */
#include <jni.h>
#include <pthread.h>
#include <stdarg.h>
#include <stddef.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>

static unsigned char used[400];
#define R(name) (used[offsetof(struct JNINativeInterface_, name) / sizeof(void *)] = 1, (*env)->name)
/* Each call is preceded by a check, or -Xcheck:jni warns of nearly every one. R is for the two calls inside a critical region. */
#define F(name) ((void)(*env)->ExceptionCheck(env), R(name))
static jclass baseClass, subClass; static jobject target;
static jlong float_bits(jfloat f) { union { jfloat f; jint i; } u; u.f = f; return u.i; }
static jlong double_bits(jdouble d) { union { jdouble d; jlong l; } u; u.d = d; return u.l; }
static jlong str_hash(JNIEnv *env, jstring s) {
    if (!s) return -1;
    const char *u = F(GetStringUTFChars)(env, s, NULL); jlong h = 7;
    for (const char *p = u; *p; p++) h = h * 31 + (unsigned char)*p;
    F(ReleaseStringUTFChars)(env, s, u); F(DeleteLocalRef)(env, s); return h;
}
static jlong sink_of(JNIEnv *env) {
    static jfieldID id; if (!id) id = F(GetStaticFieldID)(env, baseClass, "sink", "J");
    return F(GetStaticLongField)(env, baseClass, id);
}
'''
names = '\n'.join(f'    "{n}",' for n in fnames)
tail = f'''
static const char *fnames[] = {{
{names}
}};
JNIEXPORT void JNICALL Java_JniTable_missing(JNIEnv *env, jclass cls) {{
    int n = 0;
    for (int k = 0; k < (int)(sizeof fnames / sizeof *fnames); k++) if (!used[k + 4]) {{ printf("never called: %s\\n", fnames[k]); n++; }}
    printf("table functions %d, never called %d\\n", (int)(sizeof fnames / sizeof *fnames), n);
    fflush(stdout);
}}
'''
open(os.path.join(here, 'JniTable.native', 'jnitable.c'), 'w').write(head + '\n\n'.join(c) + '\n' + rest_c + tail)

loops = '\n'.join(f'        run("{n}", i -> {e}, {k});' for n, e, k in items)
# Loops are split into methods: one method holds 64 KB of bytecode at most.
chunks = []
ls = loops.split('\n')
for j in range(0, len(ls), 40):
    chunks.append(f'    static void part{j // 40}() {{\n' + '\n'.join(ls[j:j+40]) + '\n    }')
calls = ' '.join(f'part{j}();' for j in range(len(chunks)))
ja = '\n'.join(f'    static final {t}[] ja_{t} = new {t}[113];' for t in P)
fill = ' '.join(f'ja_{t}[k] = {("(k & 1) != 0" if t == "boolean" else f"({t}) (k * 7)")};' for t in P)
src = f'''// Generated by gen-table.py. Every function of the JNI table, once and 100,000 times, with collections running beside it.
// native: libjnitable.so jnitable.c
// vm: -Xmx256m
// release: 21
// timeout: 240
public class JniTable {{
{chr(10).join(java)}
    static native void missing();

    static class Base {{
        static volatile long sink;
{chr(10).join(fields)}
{chr(10).join(methods)}
    }}
    static class Sub extends Base {{
{chr(10).join(subs)}
    }}
    static long mix(int a, long b, float c, double d, boolean z, byte by, char ch, short sh, String s) {{
        long h = a;
        h = h * 31 + b; h = h * 31 + Float.floatToRawIntBits(c); h = h * 31 + Double.doubleToRawLongBits(d);
        h = h * 31 + (z ? 1 : 2); h = h * 31 + by; h = h * 31 + ch; h = h * 31 + sh; return h * 31 + s.hashCode();
    }}
{ja}
    static {{
        for (int k = 0; k < 113; k++) {{ {fill} }}
    }}
    interface Op {{ long at(int i); }}
    static long total(Op op, int count) {{
        long h = 0;
        for (int i = 0; i < count; i++) h = h * 1000003 + op.at(i);
        return h;
    }}
    static int scale = 1;
    static void run(String name, Op op, int count) {{
        long t = System.nanoTime();
        long one = op.at(1);
        System.out.println(name + " " + one + " " + total(op, Math.max(1, count / scale)));
        if (System.getProperty("times") != null) System.err.println("time " + name + " " + (System.nanoTime() - t) / 1000000);
    }}
{chr(10).join(chunks)}
{rest_j}
    public static void main(String[] args) throws Throwable {{
        System.loadLibrary("jnitable");
        if (args.length > 0) scale = Integer.parseInt(args[0]);
        init(Base.class, Sub.class, new Sub());
        Thread collector = new Thread(() -> {{
            Object[] keep = new Object[64];
            for (int k = 0; !stop; k++) {{
                keep[k & 63] = new byte[10000];
                if (k % 2000 == 0) {{ System.gc(); try {{ Thread.sleep(20); }} catch (InterruptedException e) {{ return; }} }}
            }}
        }});
        collector.start();
        {calls}
        rest();
        stop = true; collector.join();
        missing();
    }}
    static volatile boolean stop;
}}
'''
open(os.path.join(here, 'JniTable.java'), 'w').write(src)
