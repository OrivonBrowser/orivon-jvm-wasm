import java.io.*;
import java.lang.classfile.*;
import java.lang.classfile.attribute.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.lang.reflect.AccessFlag;
import java.nio.file.*;
import java.util.*;
import java.util.function.*;
import java.util.zip.*;

import static java.lang.constant.ConstantDescs.*;

/**
 * Writes the class files of all cases: Gen <folder> [<first seed> <last seed>], into <folder>/cases.zip and <folder>/cases.txt
 * ("<name> <flags> <how many vectors> <family> <what>"). The families are Ops, Flow, Calls and Shapes; a case is a method body, the
 * arguments it is tried with, and the classes it needs.
 *
 * Each body is there three times: `body`; `caller`, which calls it with a value of its own below the arguments; `loop`, where the
 * body stands within a loop, so that code entered in the middle of the loop has it, and what it throws is caught there.
 */
public class Gen {
  static final ClassDesc SINK = ClassDesc.of("rt.Sink"), S = ClassDesc.of("rt.S"), CASE = ClassDesc.of("rt.Case"),
    THROWABLE = CD_Throwable, UNSAFE = ClassDesc.of("jdk.internal.misc.Unsafe"), MATH = ClassDesc.of("java.lang.Math"), NPE = ClassDesc.of("java.lang.NullPointerException");
  static final TypeKind I = TypeKind.INT, J = TypeKind.LONG, F = TypeKind.FLOAT, D = TypeKind.DOUBLE, A = TypeKind.REFERENCE, V = TypeKind.VOID;

  /** An argument that instructions make. */
  interface Make { void push(E e); }
  interface Body { void emit(E e); }
  static final class NoLoop extends RuntimeException {}

  /** Where a body is written to. In a loop a return is a jump to the loop's next round. */
  static final class E {
    final CodeBuilder c;
    final ClassDesc self;
    final int params;          // slots of the arguments; the body's own locals follow
    Label next;                // in a loop
    int result;
    int acc = -1;
    int seq;
    E(CodeBuilder c, ClassDesc self, int params) { this.c = c; this.self = self; this.params = params; }
    /** Returns the value on the stack, which has nothing else. */
    void ret(TypeKind k) {
      if (next == null) { c.return_(k); return; }
      if (k != V) c.storeLocal(k, result);
      c.goto_w(next);
    }
    /** The same with other values left below. */
    void leave(TypeKind k) { if (next != null) throw new NoLoop(); c.return_(k); }
    void noLoop() { if (next != null) throw new NoLoop(); }
    void push(Object v) {
      switch (v) {
        case null -> c.aconst_null();
        case Make m -> m.push(this);
        case Boolean b -> c.loadConstant(b ? 1 : 0);
        case Byte b -> c.loadConstant((int) b);
        case Short b -> c.loadConstant((int) b);
        case Character b -> c.loadConstant((int) b);
        case Float f when f != f -> { c.ldc(c.constantPool().intEntry(Float.floatToRawIntBits(f))); c.invokestatic(CD_Float, "intBitsToFloat", MethodTypeDesc.of(CD_float, CD_int)); }
        case Double f when f != f -> { c.ldc(c.constantPool().longEntry(Double.doubleToRawLongBits(f))); c.invokestatic(CD_Double, "longBitsToDouble", MethodTypeDesc.of(CD_double, CD_long)); }
        case ConstantDesc d -> c.loadConstant(d);
        default -> throw new IllegalArgumentException("" + v);
      }
    }
    /** The same for a parameter of this type: a number for an object is boxed. */
    void push(Object v, ClassDesc type) {
      push(v);
      if (type.isPrimitive()) return;
      if (v instanceof Integer) c.invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int));
      if (v instanceof Long) c.invokestatic(CD_Long, "valueOf", MethodTypeDesc.of(CD_Long, CD_long));
    }
    void call(ClassDesc of, String name, String type) { c.invokestatic(of, name, MethodTypeDesc.ofDescriptor(type)); }
    /** An accumulator in the two locals at `slot`. */
    void sum(int slot) { acc = slot; c.lconst_1().lstore(slot); }
    /** Takes the top value into it. */
    void eat(TypeKind k) {
      switch (k) {
        case INT -> c.i2l();
        case FLOAT -> { c.invokestatic(CD_Float, "floatToRawIntBits", MethodTypeDesc.of(CD_int, CD_float)); c.i2l(); }
        case DOUBLE -> c.invokestatic(CD_Double, "doubleToRawLongBits", MethodTypeDesc.of(CD_long, CD_double));
        case REFERENCE -> call(SINK, "num", "(Ljava/lang/Object;)J");
        default -> { }
      }
      c.lload(acc).loadConstant(31L).lmul().ladd().lstore(acc);
    }
    /** The same without the bits of a NaN that arithmetic made. */
    void eatNumber(TypeKind k) {
      if (k == F) c.invokestatic(CD_Float, "floatToIntBits", MethodTypeDesc.of(CD_int, CD_float)); else c.invokestatic(CD_Double, "doubleToLongBits", MethodTypeDesc.of(CD_long, CD_double));
      eat(k == F ? I : J);
    }
    void retSum() { c.lload(acc); ret(J); }
    void far() { call(SINK, "far", "(I)I"); }
  }

  /** What a case may ask for besides. */
  static final class Opt {
    int locals = 0;                     // slots of the body beyond its arguments
    int version = ClassFile.JAVA_24_VERSION;
    int access = ClassFile.ACC_STATIC | ClassFile.ACC_PUBLIC;
    boolean oldMaps;                    // no stack maps: jsr
    boolean big;                        // too long to stand in a loop or be written with line numbers
    boolean names;                      // names of locals, for messages
    Consumer<ClassBuilder> also = b -> { };
    Map<String, byte[]> classes = new LinkedHashMap<>();   // b.<name>$<key>
    String no = "";                     // modes left out: capitals
    ClassDesc self;
    static Opt of() { return new Opt(); }
    Opt locals(int n) { locals = n; return this; }
    Opt version(int v) { version = v; oldMaps = v < 50; return this; }
    Opt also(Consumer<ClassBuilder> a) { var b = also; also = x -> { b.accept(x); a.accept(x); }; return this; }
    Opt no(String s) { no += s; return this; }
    Opt big() { big = true; return no("L"); }
    Opt names() { names = true; return this; }
    Opt with(String key, byte[] b) { classes.put(key, b); return this; }
  }

  // ---- the class file ----

  static final Map<ClassDesc, ClassHierarchyResolver.ClassHierarchyInfo> hierarchy = new HashMap<>();
  static final ClassHierarchyResolver resolver = d -> {
    var i = hierarchy.get(d);
    if (i != null) return i;
    i = ClassHierarchyResolver.ofResourceParsing(ClassLoader.getSystemClassLoader()).getClassInfo(d);
    // A class nobody has: only its name matters.
    return i != null ? i : ClassHierarchyResolver.ClassHierarchyInfo.ofClass(CD_Object);
  };
  static void known(ClassDesc c, ClassDesc parent, boolean isInterface) {
    hierarchy.put(c, isInterface ? ClassHierarchyResolver.ClassHierarchyInfo.ofInterface() : ClassHierarchyResolver.ClassHierarchyInfo.ofClass(parent));
  }
  static ClassFile file(boolean old) {
    return ClassFile.of(ClassFile.ClassHierarchyResolverOption.of(resolver),
      old ? ClassFile.StackMapsOption.DROP_STACK_MAPS : ClassFile.StackMapsOption.STACK_MAPS_WHEN_REQUIRED,
      old ? ClassFile.DeadCodeOption.KEEP_DEAD_CODE : ClassFile.DeadCodeOption.PATCH_DEAD_CODE);
  }
  /** A supporting class. */
  static byte[] cls(ClassDesc name, ClassDesc parent, int flags, Consumer<ClassBuilder> what) {
    known(name, parent, (flags & ClassFile.ACC_INTERFACE) != 0);
    return lines(file(false).build(name, b -> { b.withVersion(ClassFile.JAVA_24_VERSION, 0).withFlags(flags).withSuperclass(parent); what.accept(b); }), false);
  }
  static void init(ClassBuilder b, ClassDesc parent) {
    b.withMethodBody("<init>", MTD_void, ClassFile.ACC_PUBLIC, c -> c.aload(0).invokespecial(parent, "<init>", MTD_void).return_());
  }

  /** Gives each instruction a line of its own, so that a stack trace says which one threw. */
  static byte[] lines(byte[] b, boolean old) {
    ClassFile f = file(old);
    ClassModel m = f.parse(b);
    return f.transformClass(m, ClassTransform.transformingMethodBodies(x -> x.methodName().stringValue().matches("[^bcl].*|body|caller|loop|bcl.*"), CodeTransform.ofStateful(() -> new CodeTransform() {
      int line = 0;
      @Override public void accept(CodeBuilder c, CodeElement e) {
        if (e instanceof Instruction && line < 65000) c.lineNumber(++line);
        c.with(e);
      }
    })));
  }

  // ---- cases ----

  /** What has loops enough of its own: a few rounds of the loop around it will do. */
  static final Set<String> HEAVY = Set.of("site", "indy", "size", "deep", "flow", "knot", "local", "loop", "monitor");

  final Path out;
  final ZipOutputStream zip;
  final PrintWriter list;
  final Set<String> families;
  int count;
  final Map<String, Integer> perFamily = new TreeMap<>();
  Gen(Path out, Set<String> families) throws IOException {
    this.out = out; this.families = families;
    Files.createDirectories(out);
    zip = new ZipOutputStream(new BufferedOutputStream(Files.newOutputStream(out.resolve("cases.zip"))));
    list = new PrintWriter(Files.newBufferedWriter(out.resolve("cases.txt")));
  }
  void put(String cls, byte[] b) {
    try { zip.putNextEntry(new ZipEntry(cls.replace('.', '/') + ".class")); zip.write(b); zip.closeEntry(); } catch (IOException e) { throw new UncheckedIOException(e); }
  }
  /** A class that cases share: b.K<name>. */
  ClassDesc shared(String name, ClassDesc parent, int flags, Consumer<ClassBuilder> what) {
    ClassDesc d = ClassDesc.of("b.K" + name);
    put("b.K" + name, cls(d, parent, flags, what));
    return d;
  }
  boolean on(String family) { return families.isEmpty() || families.contains(family); }

  static int slots(MethodTypeDesc t) { int n = 0; for (ClassDesc p : t.parameterList()) n += TypeKind.from(p).slotSize(); return n; }

  /** Before a class of a case is made, for what it needs that names it. */
  ClassDesc nextName(String family) { return ClassDesc.of("b." + family + (perFamily.getOrDefault(family, 0) + 1)); }

  void add(String family, String what, String type, Body body, List<Object[]> vectors) { add(family, what, type, body, vectors, Opt.of()); }
  void add(String family, String what, String type, Body body, List<Object[]> vectors, Opt o) {
    if (!on(family)) return;
    int number = perFamily.merge(family, 1, Integer::sum);
    String name = family + number;
    ClassDesc self = ClassDesc.of("b." + name);
    MethodTypeDesc t = MethodTypeDesc.ofDescriptor(type);
    boolean[] loops = {o.no.indexOf('L') < 0};
    byte[] b;
    try {
      try { b = build(self, t, body, vectors, o, loops[0]); }
      catch (NoLoop x) { loops[0] = false; b = build(self, t, body, vectors, o, false); }
    } catch (RuntimeException x) { throw new RuntimeException(name + " " + what + ": " + x, x); }
    // The library's reader cannot read a tableswitch that ends at MAX_VALUE (its count overflows): such a class has no lines.
    if (!o.big && !o.no.contains("N")) b = lines(b, o.oldMaps);
    put("b." + name, b);
    for (var e : o.classes.entrySet()) put("b." + name + "$" + e.getKey(), e.getValue());
    boolean pure = o.classes.isEmpty() && pure(b);
    list.println(name + " x" + (pure ? "p" : "") + (HEAVY.contains(family) ? "h" : "") + o.no + (loops[0] || o.no.indexOf('L') >= 0 ? "" : "L") + " " + vectors.size() + " " + family + " " + what);
    count++;
  }
  static boolean pure(byte[] b) {
    ClassModel m = ClassFile.of().parse(b);
    for (var e : m.constantPool()) {
      if (e instanceof java.lang.classfile.constantpool.ClassEntry c && (c.asInternalName().equals("rt/S") && refs(m, "log", "next", "i", "l", "f", "d", "o", "vi", "vl", "count") || c.asInternalName().startsWith("b/K"))) return false;
    }
    return m.fields().isEmpty();
  }
  static boolean refs(ClassModel m, String... names) {
    for (var e : m.constantPool()) if (e instanceof java.lang.classfile.constantpool.MemberRefEntry r && r.owner().asInternalName().equals("rt/S") && Arrays.asList(names).contains(r.name().stringValue())) return true;
    return false;
  }

  static byte[] build(ClassDesc self, MethodTypeDesc t, Body body, List<Object[]> vectors, Opt o, boolean loops) {
    known(self, CASE, false);
    TypeKind r = TypeKind.from(t.returnType()).asLoadable();
    int params = slots(t);
    return file(o.oldMaps).build(self, cb -> {
      cb.withVersion(o.version, 0).withFlags(ClassFile.ACC_PUBLIC | ClassFile.ACC_SUPER).withSuperclass(CASE);
      init(cb, CASE);
      cb.withMethodBody("body", t, o.access, c -> body.emit(new E(c, self, params)));
      if (o.no.indexOf('C') < 0) cb.withMethodBody("caller", t, ClassFile.ACC_STATIC | ClassFile.ACC_PUBLIC, c -> {
        int s = 0;
        c.loadConstant(77);
        for (ClassDesc p : t.parameterList()) { TypeKind k = TypeKind.from(p); c.loadLocal(k, s); s += k.slotSize(); }
        c.invokestatic(self, "body", t);
        if (r != V) c.storeLocal(r, s);
        Label good = c.newLabel();
        c.loadConstant(77).if_icmpeq(good).loadConstant(-1).invokestatic(S, "log", MethodTypeDesc.of(CD_void, CD_int)).labelBinding(good);
        if (r != V) c.loadLocal(r, s);
        c.return_(r);
      });
      if (loops) cb.withMethodBody("loop", t.insertParameterTypes(t.parameterCount(), CD_int), ClassFile.ACC_STATIC | ClassFile.ACC_PUBLIC, c -> {
        int n = params + 1 + o.locals, saved = n + 1, result = saved + params, thrown = result + 2;
        c.iload(params).istore(n);
        int s = 0;
        for (ClassDesc p : t.parameterList()) { TypeKind k = TypeKind.from(p); c.loadLocal(k, s).storeLocal(k, saved + s); s += k.slotSize(); }
        switch (r) { case INT -> c.iconst_0().istore(result); case LONG -> c.lconst_0().lstore(result); case FLOAT -> c.fconst_0().fstore(result); case DOUBLE -> c.dconst_0().dstore(result); case REFERENCE -> c.aconst_null().astore(result); default -> { } }
        c.aconst_null().astore(thrown);
        Label head = c.newLabel(), end = c.newLabel(), from = c.newLabel(), to = c.newLabel(), handler = c.newLabel(), fine = c.newLabel();
        c.labelBinding(head).iload(n);
        Label more = c.newLabel();
        c.ifne(more).goto_w(end).labelBinding(more);
        c.iinc(n, -1).aconst_null().astore(thrown);
        s = 0;
        for (ClassDesc p : t.parameterList()) { TypeKind k = TypeKind.from(p); c.loadLocal(k, saved + s).storeLocal(k, s); s += k.slotSize(); }
        E e = new E(c, self, params);
        e.next = head; e.result = result;
        c.labelBinding(from);
        body.emit(e);
        c.labelBinding(to);
        c.labelBinding(handler).astore(thrown).goto_w(head);
        c.labelBinding(end).aload(thrown).ifnull(fine).aload(thrown).athrow().labelBinding(fine);
        if (r != V) c.loadLocal(r, result);
        c.return_(r);
        c.exceptionCatchAll(from, to, handler);
      });
      o.also.accept(cb);
      List<String> parts = new ArrayList<>();
      for (int mode = 0; mode < 3; mode++) {
        if (mode == 1 && o.no.indexOf('C') >= 0 || mode == 2 && !loops) continue;
        String to = mode == 0 ? "body" : mode == 1 ? "caller" : "loop";
        for (int i = 0; i < vectors.size(); i++) {
          int v = i; boolean loop = mode == 2;
          String part = to.charAt(0) + "" + i + "v";
          parts.add(part);
          cb.withMethodBody(part, MethodTypeDesc.of(CD_void, SINK, CD_int), ClassFile.ACC_STATIC, c -> {
            Label from = c.newLabel(), upto = c.newLabel(), handler = c.newLabel();
            c.aload(0).loadConstant(v).invokevirtual(SINK, "begin", MethodTypeDesc.of(CD_void, CD_int));
            c.labelBinding(from);
            E e = new E(c, self, 2);
            if (r != V) c.aload(0);
            Object[] args = vectors.get(v);
            for (int a = 0; a < args.length; a++) e.push(args[a], t.parameterType(a));
            if (loop) c.iload(1);
            c.invokestatic(self, to, loop ? t.insertParameterTypes(t.parameterCount(), CD_int) : t);
            if (r == V) c.aload(0).invokevirtual(SINK, "v", MTD_void);
            else c.invokevirtual(SINK, "r", MethodTypeDesc.of(CD_void, r == A ? CD_Object : r.upperBound()));
            c.labelBinding(upto).return_();
            c.labelBinding(handler).aload(0).swap().invokevirtual(SINK, "t", MethodTypeDesc.of(CD_void, THROWABLE)).return_();
            c.exceptionCatchAll(from, upto, handler);
          });
        }
      }
      cb.withMethodBody("run", MethodTypeDesc.of(CD_void, SINK, CD_int, CD_int), ClassFile.ACC_PUBLIC, c -> {
        for (int mode = 0; mode < 3; mode++) {
          Label skip = c.newLabel(), go = c.newLabel();
          c.iload(2).loadConstant(mode).if_icmpeq(go).goto_w(skip).labelBinding(go);
          for (String p : parts) if (p.charAt(0) == "bcl".charAt(mode)) {
            c.aload(1).iload(3).invokestatic(self, p, MethodTypeDesc.of(CD_void, SINK, CD_int));
            c.aload(1).invokestatic(S, "flush", MethodTypeDesc.of(CD_void, SINK));
          }
          c.labelBinding(skip);
        }
        c.return_();
      });
    });
  }

  static List<Object[]> one(Object... v) { return List.<Object[]>of(v); }
  static List<Object[]> each(Object... v) { List<Object[]> l = new ArrayList<>(); for (Object x : v) l.add(new Object[] {x}); return l; }
  static List<Object[]> pairs(Object[] a, Object[] b) { List<Object[]> l = new ArrayList<>(); for (Object x : a) for (Object y : b) l.add(new Object[] {x, y}); return l; }

  public static void main(String[] args) throws Exception {
    int from = args.length > 1 ? Integer.parseInt(args[1]) : 1, to = args.length > 2 ? Integer.parseInt(args[2]) : 300;
    Set<String> f = new HashSet<>(); for (int i = 3; i < args.length; i++) f.add(args[i]);
    Gen g = new Gen(Path.of(args[0]), f);
    g.put("rt.S", Files.readAllBytes(Path.of(System.getProperty("rt"), "rt/S.class")));
    Ops.all(g);
    Shapes.all(g);
    Calls.all(g);
    Flow.all(g, from, to);
    g.zip.close(); g.list.close();
    System.out.println(g.count + " cases " + g.perFamily);
  }
}
