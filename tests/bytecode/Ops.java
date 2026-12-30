import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

import static java.lang.constant.ConstantDescs.*;

/** Each instruction that works on values, with all its types and the edges of them: arithmetic, constants, locals, the stack, arrays, fields, casts, monitors. */
final class Ops {
  static final Object[] INTS = {0, 1, -1, 2, 7, 31, 32, 33, 63, 64, -128, 128, 255, 256, 32767, -32768, 65535, 65536, Integer.MAX_VALUE, Integer.MIN_VALUE, 0x12345678, -1234567};
  static final Object[] LONGS = {0L, 1L, -1L, 2L, 10L, 255L, 1L << 31, -(1L << 31), (1L << 31) - 1, 1L << 32, (1L << 32) - 1, (1L << 53) + 1, Long.MAX_VALUE, Long.MIN_VALUE, 0x123456789abcdef0L, -987654321012L};
  static final Object[] FLOATS = {0f, -0f, 1f, -1f, 1.5f, -2.5f, 0.1f, Float.MIN_VALUE, -Float.MIN_VALUE, Float.MIN_NORMAL, Float.MAX_VALUE, -Float.MAX_VALUE, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY, Float.NaN,
    Float.intBitsToFloat(0xffc12345), Float.intBitsToFloat(0x7f800001), 2147483648f, -2147483648f, 2147483520f, 9.223372e18f, 16777217f};
  static final Object[] DOUBLES = {0d, -0d, 1d, -1d, 1.5, -2.5, 0.1, Double.MIN_VALUE, -Double.MIN_VALUE, Double.MIN_NORMAL, Double.MAX_VALUE, -Double.MAX_VALUE, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY, Double.NaN,
    Double.longBitsToDouble(0xfff8123456789abcL), Double.longBitsToDouble(0x7ff0000000000001L), 2147483648d, -2147483649d, 2147483647.5, 9.223372036854775807e18, 1e300, 3.4028235677973366e38, 1.401298464324817e-45 / 2};
  static Object[] edges(char k) { return switch (k) { case 'I' -> INTS; case 'J' -> LONGS; case 'F' -> FLOATS; case 'D' -> DOUBLES; default -> throw new IllegalArgumentException(); }; }
  static final TypeKind I = Gen.I, J = Gen.J, F = Gen.F, D = Gen.D, A = Gen.A;
  static TypeKind kind(char k) { return switch (k) { case 'I', 'B', 'C', 'S', 'Z' -> I; case 'J' -> J; case 'F' -> F; case 'D' -> D; default -> A; }; }
  static final String OBJ = "Ljava/lang/Object;", STR = "Ljava/lang/String;";
  static Gen g;

  static void op(CodeBuilder c, String name) {
    Opcode o = Opcode.valueOf(name.toUpperCase());
    c.with(name.matches("[ilfd]2[ilfdbcs]") ? ConvertInstruction.of(o) : OperatorInstruction.of(o));
  }
  static List<Object[]> few(List<Object[]> l, int step) { List<Object[]> r = new ArrayList<>(); for (int i = 0; i < l.size(); i += step) r.add(l.get(i)); return r; }
  static <T> List<List<T>> split(List<T> l, int n) { List<List<T>> r = new ArrayList<>(); for (int i = 0; i < l.size(); i += n) r.add(l.subList(i, Math.min(l.size(), i + n))); return r; }

  static void all(Gen gen) {
    g = gen;
    arithmetic(); constants(); locals(); stack(); arrays(); fields(); casts(); monitors(); intrinsics();
  }

  static void arithmetic() {
    for (char k : "IJFD".toCharArray()) {
      String p = String.valueOf(k == 'J' ? 'l' : Character.toLowerCase(k));
      List<String> two = new ArrayList<>(List.of("add", "sub", "mul", "div", "rem"));
      if (k == 'I' || k == 'J') two.addAll(List.of("and", "or", "xor", "shl", "shr", "ushr"));
      two.addAll(k == 'I' ? List.of() : k == 'J' ? List.of("cmp") : List.of("cmpl", "cmpg"));
      for (String o : two) {
        String name = p + o;
        char right = o.endsWith("shl") || o.endsWith("shr") ? 'I' : k;
        char r = o.startsWith("cmp") ? 'I' : k;
        String type = "(" + k + right + ")" + r;
        List<Object[]> v = Gen.pairs(edges(k), edges(right));
        int part = 0;
        for (var vs : split(v, 200)) g.add("arith", name + " part " + ++part, type, e -> { e.c.loadLocal(kind(k), 0).loadLocal(kind(right), kind(k).slotSize()); op(e.c, name); e.ret(kind(r)); }, vs);
        // One side is a constant, and the operation stands between others.
        for (Object x : edges(right)) g.add("arithc", name + " constant right " + x, "(" + k + ")" + r, e -> { e.c.loadLocal(kind(k), 0); e.push(x); op(e.c, name); e.ret(kind(r)); }, Gen.each(edges(k)));
        for (Object x : edges(k)) g.add("arithc", name + " constant left " + x, "(" + right + ")" + r, e -> { e.push(x); e.c.loadLocal(kind(right), 0); op(e.c, name); e.ret(kind(r)); }, Gen.each(edges(right)));
        // A NaN's bits, where no arithmetic made them.
        g.add("arith", name + " twice, values below", type, e -> {
          e.sum(20);
          e.c.loadLocal(kind(k), 0).loadLocal(kind(k), 0).loadLocal(kind(right), kind(k).slotSize()); op(e.c, name);
          if (r == 'F') { e.c.fconst_0(); e.c.fcmpl(); e.eat(I); } else if (r == 'D') { e.c.dconst_0(); e.c.dcmpg(); e.eat(I); } else e.eat(kind(r));
          e.eat(kind(k)); e.c.loadLocal(kind(right), kind(k).slotSize()); e.eat(kind(right)); e.c.lload(20); if (r == 'I') { e.c.l2i(); e.ret(I); } else if (r == 'J') e.ret(J); else if (r == 'F') { e.c.l2f(); e.ret(F); } else { e.c.l2d(); e.ret(D); }
        }, few(v, 7), Gen.Opt.of().locals(24));
      }
      List<String> one = new ArrayList<>(List.of(p + "neg"));
      for (char t : (k == 'I' ? "ilfdbcs" : "ilfd").toCharArray()) if (t != p.charAt(0)) one.add(p + "2" + t);
      for (String o : one) {
        char r = o.endsWith("neg") ? k : switch (o.charAt(2)) { case 'l' -> 'J'; case 'f' -> 'F'; case 'd' -> 'D'; default -> 'I'; };
        g.add("arith", o, "(" + k + ")" + r, e -> { e.c.loadLocal(kind(k), 0); op(e.c, o); e.ret(kind(r)); }, Gen.each(edges(k)));
        for (Object x : edges(k)) g.add("arithc", o + " of constant " + x, "()" + r, e -> { e.push(x); op(e.c, o); e.ret(kind(r)); }, Gen.one());
        if (o.equals("fneg")) g.add("arith", "fneg, a NaN's bits", "(F)I", e -> { e.c.fload(0).fneg().invokestatic(CD_Float, "floatToRawIntBits", MethodTypeDesc.of(CD_int, CD_float)); e.ret(I); }, Gen.each(FLOATS));
        if (o.equals("dneg")) g.add("arith", "dneg, a NaN's bits", "(D)J", e -> { e.c.dload(0).dneg().invokestatic(CD_Double, "doubleToRawLongBits", MethodTypeDesc.of(CD_long, CD_double)); e.ret(J); }, Gen.each(DOUBLES));
      }
    }
    // Every branch on a condition: forward, over nothing, and backward; and after each comparison of numbers.
    String[] ones = {"IFEQ", "IFNE", "IFLT", "IFGE", "IFGT", "IFLE"}, twos = {"IF_ICMPEQ", "IF_ICMPNE", "IF_ICMPLT", "IF_ICMPGE", "IF_ICMPGT", "IF_ICMPLE"};
    for (String o : ones) {
      branch(o, "(I)I", e -> e.c.iload(0), Gen.each(INTS));
      for (String cmp : List.of("lcmp", "fcmpl", "fcmpg", "dcmpl", "dcmpg")) {
        char k = cmp.charAt(0) == 'l' ? 'J' : Character.toUpperCase(cmp.charAt(0));
        branch(o, "(" + k + k + ")I", e -> { e.c.loadLocal(kind(k), 0).loadLocal(kind(k), kind(k).slotSize()); op(e.c, cmp); }, few(Gen.pairs(edges(k), edges(k)), 3), cmp);
      }
      for (Object x : new Object[] {0, 1, -1, Integer.MIN_VALUE}) branch(o, "()I", e -> e.push(x), Gen.one(), "constant " + x);
    }
    for (String o : twos) branch(o, "(II)I", e -> e.c.iload(0).iload(1), few(Gen.pairs(INTS, INTS), 3));
    Object[] objects = {null, "a", "b", 5};
    for (String o : List.of("IF_ACMPEQ", "IF_ACMPNE")) branch(o, "(" + OBJ + OBJ + ")I", e -> e.c.aload(0).aload(1), Gen.pairs(objects, new Object[] {null, "a"}));
    for (String o : List.of("IFNULL", "IFNONNULL")) { branch(o, "(" + OBJ + ")I", e -> e.c.aload(0), Gen.each(objects)); branch(o, "()I", e -> e.c.aconst_null(), Gen.one(), "constant null"); }
  }
  static void branch(String o, String type, Gen.Body push, List<Object[]> v) { branch(o, type, push, v, ""); }
  static void branch(String o, String type, Gen.Body push, List<Object[]> v, String how) {
    Opcode op = Opcode.valueOf(o);
    g.add("branch", o + " forward " + how, type, e -> { Label t = e.c.newLabel(); push.emit(e); e.c.with(BranchInstruction.of(op, t)); e.c.iconst_1(); e.ret(I); e.c.labelBinding(t).iconst_2(); e.ret(I); }, v);
    g.add("branch", o + " to the next instruction " + how, type, e -> { Label t = e.c.newLabel(); push.emit(e); e.c.with(BranchInstruction.of(op, t)).labelBinding(t).iconst_3(); e.ret(I); }, v);
    // Backward, five times at most.
    g.add("branch", o + " backward " + how, type, e -> {
      Label head = e.c.newLabel(), out = e.c.newLabel(); int n = e.params;
      e.c.iconst_0().istore(n).labelBinding(head).iinc(n, 1).iload(n).iconst_5().if_icmpge(out);
      push.emit(e); e.c.with(BranchInstruction.of(op, head)).labelBinding(out).iload(n); e.ret(I);
    }, v, Gen.Opt.of().locals(1));
  }

  static void constants() {
    String[] shorts = {"ICONST_M1", "ICONST_0", "ICONST_1", "ICONST_2", "ICONST_3", "ICONST_4", "ICONST_5", "LCONST_0", "LCONST_1", "FCONST_0", "FCONST_1", "FCONST_2", "DCONST_0", "DCONST_1", "ACONST_NULL"};
    for (String s : shorts) { char k = s.charAt(0) == 'L' ? 'J' : s.charAt(0); g.add("const", s, "()" + (k == 'A' ? OBJ : k), e -> { e.c.with(ConstantInstruction.ofIntrinsic(Opcode.valueOf(s))); e.ret(kind(k)); }, Gen.one()); }
    for (int v : new int[] {-128, -127, -1, 0, 1, 126, 127}) g.add("const", "bipush " + v, "()I", e -> { e.c.bipush(v); e.ret(I); }, Gen.one());
    for (int v : new int[] {-32768, -32767, -129, -1, 0, 128, 255, 256, 32767}) g.add("const", "sipush " + v, "()I", e -> { e.c.sipush(v); e.ret(I); }, Gen.one());
    for (char k : "IJFD".toCharArray()) for (Object x : edges(k)) for (boolean wide : new boolean[] {false, true}) {
      if (wide || k == 'I' || k == 'F') g.add("const", (k == 'J' || k == 'D' ? "ldc2_w " : wide ? "ldc_w " : "ldc ") + x + (x instanceof Float f && f != f ? Integer.toHexString(Float.floatToRawIntBits(f)) : ""), "()" + (k == 'F' ? 'I' : k == 'D' ? 'J' : k), e -> {
        var pool = e.c.constantPool();
        var entry = switch (x) { case Integer i -> pool.intEntry(i); case Long l -> pool.longEntry(l); case Float f -> pool.floatEntry(f); default -> pool.doubleEntry((Double) x); };
        e.c.with(ConstantInstruction.ofLoad(k == 'J' || k == 'D' ? Opcode.LDC2_W : wide ? Opcode.LDC_W : Opcode.LDC, entry));
        // The bits: a constant is moved, not computed with.
        if (k == 'F') { e.c.invokestatic(CD_Float, "floatToRawIntBits", MethodTypeDesc.of(CD_int, CD_float)); e.ret(I); } else if (k == 'D') { e.c.invokestatic(CD_Double, "doubleToRawLongBits", MethodTypeDesc.of(CD_long, CD_double)); e.ret(J); } else e.ret(kind(k));
      }, Gen.one());
    }
    ConstantDesc[] loads = {"", "text", "\u0000\ud83d\ude00\uffff", CD_String, CD_int.arrayType(), CD_Object.arrayType(3), ClassDesc.of("java.util.Map$Entry"), MTD_void, MethodTypeDesc.ofDescriptor("(IJFD" + STR + "[[I)" + OBJ),
      MethodTypeDesc.ofDescriptor("(BZSC)V"),
      MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, CD_Integer, "parseInt", MethodTypeDesc.ofDescriptor("(" + STR + ")I")),
      MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.VIRTUAL, CD_String, "length", MethodTypeDesc.ofDescriptor("()I")),
      MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.INTERFACE_VIRTUAL, CD_List, "size", MethodTypeDesc.ofDescriptor("()I")),
      MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.INTERFACE_STATIC, CD_List, "of", MethodTypeDesc.ofDescriptor("()Ljava/util/List;")),
      MethodHandleDesc.ofConstructor(ClassDesc.of("java.util.ArrayList"), CD_int),
      MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.STATIC_GETTER, Gen.S, "i", CD_int), MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.STATIC_SETTER, Gen.S, "l", CD_long),
      MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.GETTER, ClassDesc.of("java.awt.Point"), "x", CD_int), MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.SETTER, ClassDesc.of("java.awt.Point"), "y", CD_int),
      // What cannot be resolved.
      ClassDesc.of("b.Nowhere"), ClassDesc.of("b.Nowhere").arrayType(), ClassDesc.of("java.lang.StringLatin1"), MethodTypeDesc.of(ClassDesc.of("b.Nowhere")),
      MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, CD_Integer, "nothing", MTD_void), MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.VIRTUAL, CD_Integer, "parseInt", MethodTypeDesc.ofDescriptor("(" + STR + ")I")),
      MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.STATIC_GETTER, CD_Integer, "value", CD_int)};
    for (ConstantDesc d : loads) for (boolean wide : new boolean[] {false, true}) g.add("const", (wide ? "ldc_w " : "ldc ") + (d instanceof String s ? "string " + s.length() : d instanceof ClassDesc c ? "class " + c.descriptorString() : d), "()" + OBJ, e -> {
      e.c.with(ConstantInstruction.ofLoad(wide ? Opcode.LDC_W : Opcode.LDC, e.c.constantPool().loadableConstantEntry(d))); e.ret(A);
    }, Gen.one());
    dynamic();
    // With many constants before it, so that its place takes two bytes.
    g.add("const", "ldc_w past 255", "()J", e -> { e.sum(0); for (int i = 0; i < 300; i++) { e.c.loadConstant(1000000 + i); e.eat(I); } for (int i = 0; i < 20; i++) { e.c.ldc("s" + i); e.eat(A); } e.retSum(); }, Gen.one(), Gen.Opt.of().locals(2));
  }
  /** Constants that a method computes, of every type; whose method fails, gives the wrong type, or needs itself. */
  static void dynamic() {
    ClassDesc lookup = CD_MethodHandles_Lookup;
    String boot = "(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/Class;)Ljava/lang/Object;";
    record Dyn(String what, ClassDesc type, java.util.function.Consumer<CodeBuilder> body) {}
    var box = new LinkedHashMap<String, Dyn>();
    Object[][] t = {{CD_boolean, CD_Boolean, 1}, {CD_byte, CD_Byte, -7}, {CD_char, CD_Character, 65000}, {CD_short, CD_Short, -300}, {CD_int, CD_Integer, 123456789}, {CD_long, CD_Long, 1L << 40}, {CD_float, CD_Float, 1.5f}, {CD_double, CD_Double, -0.1}};
    List<Dyn> all = new ArrayList<>();
    for (Object[] x : t) all.add(new Dyn("a " + ((ClassDesc) x[0]).displayName(), (ClassDesc) x[0], c -> c.loadConstant((ConstantDesc) x[2]).invokestatic((ClassDesc) x[1], "valueOf", MethodTypeDesc.of((ClassDesc) x[1], (ClassDesc) x[0])).areturn()));
    all.add(new Dyn("a String", CD_String, c -> c.ldc("computed").areturn()));
    all.add(new Dyn("null", CD_Object, c -> c.aconst_null().areturn()));
    all.add(new Dyn("null for an int", CD_int, c -> c.aconst_null().areturn()));
    all.add(new Dyn("an int from a Short", CD_int, c -> c.loadConstant(4).i2s().invokestatic(CD_Short, "valueOf", MethodTypeDesc.of(CD_Short, CD_short)).areturn()));
    all.add(new Dyn("of the wrong type", CD_Integer, c -> c.ldc("no").areturn()));
    all.add(new Dyn("whose method throws", CD_Object, c -> c.new_(ClassDesc.of("java.lang.IllegalStateException")).dup().ldc("no constant").invokespecial(ClassDesc.of("java.lang.IllegalStateException"), "<init>", MethodTypeDesc.of(CD_void, CD_String)).athrow()));
    all.add(new Dyn("whose method throws an Error", CD_long, c -> c.new_(ClassDesc.of("java.lang.InternalError")).dup().ldc("bad").invokespecial(ClassDesc.of("java.lang.InternalError"), "<init>", MethodTypeDesc.of(CD_void, CD_String)).athrow()));
    for (Dyn d : all) {
      ClassDesc self = g.nextName("condy");
      var desc = DynamicConstantDesc.ofNamed(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self, "make", MethodTypeDesc.ofDescriptor(boot)), "it", d.type);
      TypeKind k = TypeKind.from(d.type).asLoadable();
      g.add("condy", "a dynamic constant: " + d.what, "()" + (d.type.isPrimitive() ? k.upperBound().descriptorString() : OBJ), e -> { e.c.ldc(e.c.constantPool().loadableConstantEntry(desc)); e.ret(k); }, Gen.one(new Object[0]),
        Gen.Opt.of().also(b -> b.withMethodBody("make", MethodTypeDesc.ofDescriptor(boot), 9, d.body)));
    }
    ClassDesc self = g.nextName("condy");
    var mh = MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self, "make", MethodTypeDesc.ofDescriptor("(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/Class;[Ljava/lang/Object;)Ljava/lang/Object;"));
    var inner = DynamicConstantDesc.ofNamed(mh, "inner", CD_int);
    var outer = DynamicConstantDesc.ofNamed(mh, "outer", CD_int, inner, inner, 5, 6L, "x");
    g.add("condy", "a dynamic constant that takes others", "()I", e -> { e.c.ldc(e.c.constantPool().loadableConstantEntry(outer)); e.ret(I); }, Gen.one(new Object[0]),
      Gen.Opt.of().also(b -> b.withMethodBody("make", mh.invocationType(), 9, c -> c.aload(3).arraylength().iconst_1().iadd().invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int)).areturn())));
    ClassDesc self2 = g.nextName("condy");
    var round = DynamicConstantDesc.ofNamed(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self2, "make", MethodTypeDesc.ofDescriptor(boot)), "round", CD_Object);
    g.add("condy", "a dynamic constant that needs itself", "()" + OBJ, e -> { e.c.ldc(e.c.constantPool().loadableConstantEntry(round)); e.ret(A); }, Gen.one(new Object[0]),
      Gen.Opt.of().also(b -> b.withMethodBody("make", MethodTypeDesc.ofDescriptor(boot), 9, c -> { c.ldc(c.constantPool().loadableConstantEntry(round)); c.areturn(); })));
  }

  static void locals() {
    Object[] value = {0x1234567, 0x123456789abcdefL, 1.25f, -2.5e200, "text"};
    char[] ks = {'I', 'J', 'F', 'D', 'A'};
    for (int t = 0; t < 5; t++) {
      char k = ks[t]; TypeKind kd = kind(k); String p = k == 'J' ? "L" : "" + k; Object x = value[t]; String ty = k == 'A' ? OBJ : "" + k;
      for (int slot : new int[] {0, 1, 2, 3, 4, 7, 63, 64, 65, 254, 255, 256, 300, 65533}) for (int form = 0; form < 3; form++) {
        if (form == 0 && slot > 3 || form == 1 && slot > 255) continue;
        int f = form;
        g.add("local", (form == 0 ? "short" : form == 1 ? "plain" : "wide") + " " + p + "store and load at " + slot, "(" + ty + ")" + ty, e -> {
          e.c.loadLocal(kd, 0);
          Opcode store = Opcode.valueOf(p + "STORE" + (f == 0 ? "_" + slot : f == 1 ? "" : "_W")), load = Opcode.valueOf(p + "LOAD" + (f == 0 ? "_" + slot : f == 1 ? "" : "_W"));
          e.c.with(StoreInstruction.of(store, slot));
          // Another value in between, so that it is not the stack that answers.
          e.push(x); e.c.with(k == 'J' || k == 'D' ? StackInstruction.of(Opcode.POP2) : StackInstruction.of(Opcode.POP));
          e.c.with(LoadInstruction.of(load, slot)); e.ret(kd);
        }, Gen.each(x, k == 'A' ? null : x), slot > 1000 ? Gen.Opt.of().big().locals(slot + 2) : Gen.Opt.of().locals(slot + 2));
      }
    }
    for (int slot : new int[] {0, 1, 3, 4, 255, 256, 65534}) for (int by : new int[] {0, 1, -1, 127, -128, 128, -129, 32767, -32768}) for (boolean wide : new boolean[] {false, true}) {
      if (!wide && (slot > 255 || by > 127 || by < -128)) continue;
      g.add("local", (wide ? "wide " : "") + "iinc " + slot + " by " + by, "(I)I", e -> { e.c.iload(0).istore(slot).iload(slot); e.c.with(IncrementInstruction.of(slot, by)); if (wide && slot < 256 && by >= -128 && by < 128) e.c.nop(); e.c.iload(slot).ixor(); e.ret(I); },
        Gen.each(0, -1, Integer.MAX_VALUE, Integer.MIN_VALUE, 5), slot > 1000 ? Gen.Opt.of().big().locals(slot) : Gen.Opt.of().locals(slot + 1));
    }
    // One place used for one type after another, and halves of a long written over.
    for (int a = 0; a < 5; a++) for (int b = 0; b < 5; b++) for (int shift = -1; shift <= 1; shift++) {
      char ka = ks[a], kb = ks[b]; Object xa = value[a], xb = value[b]; int s = shift;
      g.add("local", ka + " and then " + kb + " " + shift + " beside it", "(I)J", e -> {
        e.sum(1); int slot = 5;
        Label other = e.c.newLabel(), join = e.c.newLabel();
        e.push(xa); e.c.storeLocal(kind(ka), slot); e.c.loadLocal(kind(ka), slot);
        e.push(xb); e.c.storeLocal(kind(kb), slot + s); e.eat(kind(ka));
        e.c.iload(0).ifeq(other).loadLocal(kind(kb), slot + s); e.eat(kind(kb));
        e.push(xa); e.c.storeLocal(kind(ka), slot); e.c.goto_(join).labelBinding(other);
        e.push(7); e.far(); e.eat(I);
        e.c.loadLocal(kind(kb), slot + s); e.eat(kind(kb)); e.push(xa); e.c.storeLocal(kind(ka), slot);
        e.c.labelBinding(join).loadLocal(kind(ka), slot); e.eat(kind(ka)); e.retSum();
      }, Gen.each(0, 1), Gen.Opt.of().locals(9));
    }
    // More than the compiler keeps in its own variables (64).
    for (int n : new int[] {30, 62, 63, 64, 65, 66, 120, 400}) g.add("local", n + " locals of all types in a loop", "(I)J", e -> {
      e.sum(1); int base = 3;
      Object[] v = {5, 6L, 7.5f, 8.5, "nine"};
      for (int i = 0; i < n; i++) { e.push(v[i % 5]); e.c.storeLocal(kind(ks[i % 5]), base + 2 * i); }
      int count = base + 2 * n; Label head = e.c.newLabel(), out = e.c.newLabel();
      e.c.iconst_0().istore(count).labelBinding(head).iload(count).iload(0).if_icmpge(out);
      for (int i = 0; i < n; i++) {
        TypeKind k = kind(ks[i % 5]); int at = base + 2 * i;
        switch (k) { case INT -> e.c.iinc(at, i); case LONG -> e.c.lload(at).iload(count).i2l().ladd().lstore(at); case FLOAT -> e.c.fload(at).fconst_1().fadd().fstore(at); case DOUBLE -> e.c.dload(at).dconst_1().dadd().dstore(at); default -> e.c.aload(at).astore(at); }
        if (i % 40 == 39) { e.c.iload(count); e.far(); e.eat(I); }
      }
      e.c.iinc(count, 1).goto_w(head).labelBinding(out);
      for (int i = 0; i < n; i++) { e.c.loadLocal(kind(ks[i % 5]), base + 2 * i); e.eat(kind(ks[i % 5])); }
      e.retSum();
    }, Gen.each(0, 1, 5), Gen.Opt.of().locals(2 * n + 5));
  }

  // ---- the stack: each form with each combination of types, of values that are arguments, constants, and results of calls ----

  static void stack() {
    char[] small = {'I', 'F', 'A'}, large = {'J', 'D'};
    Object[][] forms = {{"POP", "s"}, {"POP2", "ss"}, {"POP2", "l"}, {"DUP", "s"}, {"DUP_X1", "ss"}, {"DUP_X2", "sss"}, {"DUP_X2", "ls"}, {"DUP2", "ss"}, {"DUP2", "l"}, {"DUP2_X1", "sss"}, {"DUP2_X1", "sl"},
      {"DUP2_X2", "ssss"}, {"DUP2_X2", "ssl"}, {"DUP2_X2", "lss"}, {"DUP2_X2", "ll"}, {"SWAP", "ss"}};
    for (Object[] f : forms) {
      String op = (String) f[0], shape = (String) f[1];
      List<String> types = List.of("");
      for (char s : shape.toCharArray()) { List<String> n = new ArrayList<>(); for (String x : types) for (char k : s == 's' ? small : large) n.add(x + k); types = n; }
      for (String ts : types) for (int how = 0; how < 3; how++) {
        int h = how;
        StringBuilder sig = new StringBuilder("(");
        for (char k : ts.toCharArray()) sig.append(k == 'A' ? OBJ : "" + k);
        Object[] v = new Object[ts.length()];
        for (int i = 0; i < v.length; i++) v[i] = value(ts.charAt(i), i);
        g.add("stack", op + " on " + ts + new String[] {" of arguments", " of constants", " of results"}[how], sig + ")J", e -> {
          int n = e.params; e.sum(n);
          e.c.loadConstant(99);  // below, and untouched
          int slot = 0; List<Character> st = new ArrayList<>(List.of('I'));
          for (int i = 0; i < v.length; i++) {
            char k = ts.charAt(i);
            if (h == 1) e.push(v[i]); else e.c.loadLocal(kind(k), slot);
            if (h == 2) switch (k) { case 'I' -> e.far(); case 'J' -> e.call(CD_Long, "reverse", "(J)J"); case 'F' -> { e.c.f2d(); e.call(CD_Math(), "nextUp", "(D)D"); e.c.d2f(); } case 'D' -> e.call(CD_Math(), "nextUp", "(D)D"); default -> e.call(CD_String, "valueOf", "(" + OBJ + ")" + STR); }
            slot += kind(k).slotSize(); st.add(k);
          }
          e.c.with(StackInstruction.of(Opcode.valueOf(op)));
          apply(op, st);
          for (int i = st.size() - 1; i >= 0; i--) e.eat(kind(st.get(i)));
          e.retSum();
        }, Gen.one(v), Gen.Opt.of().locals(2));
      }
    }
  }
  static ClassDesc CD_Math() { return Gen.MATH; }
  static Object value(char k, int i) { return switch (k) { case 'I' -> 1000 + i; case 'J' -> (1L << 40) + i; case 'F' -> 1.5f + i; case 'D' -> 2.5e100 * (i + 1); default -> "o" + i; }; }
  static boolean two(char k) { return k == 'J' || k == 'D'; }
  /** What an instruction makes of the types on the stack; false where it does not fit them. */
  static boolean apply(String op, List<Character> s) {
    int n = s.size();
    if (n < 1) return false;
    char a = s.get(n - 1), b = n > 1 ? s.get(n - 2) : 0, c = n > 2 ? s.get(n - 3) : 0, d = n > 3 ? s.get(n - 4) : 0;
    int under;      // values that the copy goes below
    int copied = two(a) ? 1 : 2;
    switch (op) {
      case "POP": if (two(a)) return false; s.remove(n - 1); return true;
      case "POP2": if (copied == 2 && (b == 0 || two(b))) return false; for (int i = 0; i < copied; i++) s.remove(s.size() - 1); return true;
      case "SWAP": if (two(a) || b == 0 || two(b)) return false; s.set(n - 1, b); s.set(n - 2, a); return true;
      case "DUP": if (two(a)) return false; copied = 1; under = 0; break;
      case "DUP_X1": if (two(a) || b == 0 || two(b)) return false; copied = 1; under = 1; break;
      case "DUP_X2": if (two(a) || b == 0) return false; copied = 1; under = two(b) ? 1 : 2; if (under == 2 && (c == 0 || two(c))) return false; break;
      case "DUP2": if (copied == 2 && (b == 0 || two(b))) return false; under = 0; break;
      case "DUP2_X1": { if (copied == 2 && (b == 0 || two(b))) return false; char x = copied == 1 ? b : c; if (x == 0 || two(x)) return false; under = 1; break; }
      default: { if (copied == 2 && (b == 0 || two(b))) return false; char x = copied == 1 ? b : c, y = copied == 1 ? c : d; if (x == 0) return false; under = two(x) ? 1 : 2; if (under == 2 && (y == 0 || two(y))) return false; }
    }
    List<Character> top = new ArrayList<>(s.subList(n - copied, n));
    s.addAll(n - copied - under, top);
    return true;
  }

  // ---- arrays ----

  static final String[] ELEMENTS = {"Z", "B", "C", "S", "I", "J", "F", "D", STR};
  static final int[] CODES = {4, 5, 8, 9, 10, 11, 6, 7};
  static String load(String t) { return switch (t) { case "Z", "B" -> "B"; case "C" -> "C"; case "S" -> "S"; case "I" -> "I"; case "J" -> "L"; case "F" -> "F"; case "D" -> "D"; default -> "A"; }; }
  static Object[] values(String t) { return switch (t) { case "Z" -> new Object[] {0, 1, 2, 3, 255, -1, 256}; case "B", "C", "S" -> new Object[] {0, 1, -1, 127, 128, 255, 256, 32767, 32768, 65535, 65536, Integer.MIN_VALUE};
    case "I" -> INTS; case "J" -> LONGS; case "F" -> FLOATS; case "D" -> DOUBLES; default -> new Object[] {null, "x", ""}; }; }
  static String loadable(String t) { return switch (t) { case "Z", "B", "C", "S" -> "I"; default -> t; }; }
  /** A new array of `n`, filled with its first values. */
  static Gen.Make array(String t, int n) {
    return e -> {
      e.c.loadConstant(n);
      if (t.length() == 1) e.c.newarray(TypeKind.fromDescriptor(t)); else e.c.anewarray(ClassDesc.ofDescriptor(t));
      Object[] v = values(t);
      for (int i = 0; i < n; i++) { e.c.dup().loadConstant(i); e.push(v[(i + 1) % v.length]); e.c.with(ArrayStoreInstruction.of(Opcode.valueOf(load(t) + "ASTORE"))); }
    };
  }
  static void arrays() {
    for (String t : ELEMENTS) {
      String at = "[" + t, l = loadable(t); TypeKind k = kind(l.charAt(0));
      List<Object[]> v = new ArrayList<>();
      for (int n : new int[] {0, 1, 5}) for (int i : new int[] {-1, 0, 1, n - 1, n, n + 1, Integer.MAX_VALUE, Integer.MIN_VALUE, 1 << 30}) v.add(new Object[] {array(t, n), i});
      v.add(new Object[] {null, 0}); v.add(new Object[] {null, -1});
      Opcode lo = Opcode.valueOf(load(t) + "ALOAD"), so = Opcode.valueOf(load(t) + "ASTORE");
      for (boolean names : new boolean[] {false, true}) {
        g.add("array", lo + " of " + at + (names ? ", a loop over it before" : ""), "(" + at + "I)" + l, e -> {
          if (names) { // its length is known by then
            Label head = e.c.newLabel(), out = e.c.newLabel();
            e.c.iconst_0().istore(2).labelBinding(head).iload(2).aload(0).arraylength().if_icmpge(out).aload(0).iload(2).with(ArrayLoadInstruction.of(lo)).with(StackInstruction.of(k.slotSize() == 2 ? Opcode.POP2 : Opcode.POP)).iinc(2, 1).goto_(head).labelBinding(out);
          }
          e.c.aload(0).iload(1).with(ArrayLoadInstruction.of(lo)); e.ret(k); }, v, Gen.Opt.of().locals(1));
        for (Object x : names ? new Object[] {values(t)[1]} : values(t)) {
          List<Object[]> w = new ArrayList<>(); for (Object[] y : x == values(t)[1] ? v : v.subList(18, v.size())) w.add(new Object[] {y[0], y[1], x});
          g.add("array", so + " into " + at + (names ? " a constant" : " " + (x instanceof String ? "string" : x)), "(" + at + "I" + l + ")" + OBJ, e -> {
            e.c.aload(0).iload(1); if (names) e.push(x); else e.c.loadLocal(k, 2); e.c.with(ArrayStoreInstruction.of(so)).aload(0); e.ret(A); }, w);
        }
      }
      // What a loop reads and writes, past the end.
      g.add("array", "a loop that writes and runs over the end of " + at, "(" + at + ")" + OBJ, e -> {
        Label head = e.c.newLabel(), from = e.c.newLabel(), to = e.c.newLabel(), h = e.c.newLabel();
        e.c.iconst_0().istore(1).labelBinding(from).labelBinding(head).aload(0).iload(1).aload(0).iload(1).with(ArrayLoadInstruction.of(lo)).with(ArrayStoreInstruction.of(so)).iinc(1, 1).goto_(head).labelBinding(to)
          .labelBinding(h).astore(2).iload(1).invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_int)).aload(0).invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_Object)).aload(2); e.ret(A);
        e.c.exceptionCatchAll(from, to, h);
      }, Gen.each(array(t, 0), array(t, 7), null), Gen.Opt.of().locals(2));
    }
    // Lengths around where the compiler stops making arrays itself (512 bytes), and what is no length.
    Object[] lengths = {0, 1, 2, 3, 7, 8, 9, 63, 64, 65, 127, 128, 129, 255, 256, 257, 511, 512, 513, 2000, -1, -2, Integer.MIN_VALUE};
    for (int i = 0; i < 8; i++) { String t = ELEMENTS[i]; g.add("array", "newarray " + t, "(I)" + OBJ, e -> { e.c.iload(0).newarray(TypeKind.fromDescriptor(t)); e.ret(A); }, Gen.each(lengths));
      for (Object n : new Object[] {0, 3, 600, -5}) g.add("array", "newarray " + t + " of a constant " + n, "()" + OBJ, e -> { e.push(n); e.c.newarray(TypeKind.fromDescriptor(t)); e.ret(A); }, Gen.one(new Object[0])); }
    for (String t : new String[] {STR, OBJ, "[I", "[[" + OBJ, "Ljava/lang/Runnable;", "Lb/Nowhere;", "Ljava/lang/StringLatin1;"}) g.add("array", "anewarray " + t, "(I)" + OBJ, e -> { e.c.iload(0).anewarray(ClassDesc.ofDescriptor(t)); e.ret(A); }, Gen.each(lengths));
    for (String t : new String[] {"B", "I", "J"}) g.add("array", "newarray " + t + " of the largest length", "(I)" + OBJ, e -> { e.c.iload(0).newarray(TypeKind.fromDescriptor(t)); e.ret(A); }, Gen.each(Integer.MAX_VALUE), Gen.Opt.of().no("LC"));
    Object[][] dims = {{1, 1}, {2, 3}, {0, 5}, {5, 0}, {-1, 2}, {2, -1}, {-1, -2}, {0, -1}};
    for (String t : new String[] {"[[I", "[[[J", "[[" + STR, "[[[[Z", "[[D"}) g.add("array", "multianewarray " + t + " with 2 lengths", "(II)" + OBJ, e -> { e.c.iload(0).iload(1).multianewarray(ClassDesc.ofDescriptor(t), 2); e.ret(A); }, List.of(dims));
    for (int n : new int[] {1, 3, 4, 20, 255}) g.add("array", "multianewarray with " + n + " lengths", "(I)" + OBJ, e -> { for (int i = 0; i < n; i++) e.c.iload(0); e.c.multianewarray(ClassDesc.ofDescriptor("[".repeat(Math.min(255, n + (n < 255 ? 1 : 0))) + "I"), n); e.ret(A); }, Gen.each(0, 1, -1));
    g.add("array", "multianewarray of a class that is not there", "(I)" + OBJ, e -> { e.c.iload(0).iload(0).multianewarray(ClassDesc.ofDescriptor("[[Lb/Nowhere;"), 2); e.ret(A); }, Gen.each(1, -1));
    g.add("array", "arraylength", "(" + OBJ + "I)I", e -> { e.c.aload(0).checkcast(ClassDesc.ofDescriptor("[I")).arraylength(); e.ret(I); }, List.of(new Object[] {array("I", 0), 0}, new Object[] {array("I", 9), 0}, new Object[] {null, 0}, new Object[] {"x", 0}));
    g.add("array", "arraylength of null", "()I", e -> { e.c.aconst_null().arraylength(); e.ret(I); }, Gen.one(new Object[0]));
    // What an array of objects takes.
    String[] holders = {OBJ, STR, "Ljava/lang/Number;", "Ljava/lang/Comparable;", "[I", "[" + OBJ, "Ljava/lang/Cloneable;", "Ljava/lang/Integer;", "Ljava/util/List;"};
    Object[] things = things();
    for (String t : holders) g.add("array", "aastore into an array of " + t, "([" + OBJ + OBJ + ")" + OBJ, e -> { e.c.aload(0).iconst_1().aload(1).aastore().aload(0); e.ret(A); }, Gen.pairs(new Object[] {(Gen.Make) e -> e.c.iconst_2().anewarray(ClassDesc.ofDescriptor(t))}, things));
  }
  static Object[] things() {
    return new Object[] {null, "s", (Gen.Make) e -> e.c.bipush(5).invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int)), (Gen.Make) e -> e.c.dconst_1().invokestatic(CD_Double, "valueOf", MethodTypeDesc.of(CD_Double, CD_double)),
      array("I", 1), array("J", 1), array(STR, 1), (Gen.Make) e -> e.c.iconst_1().iconst_1().multianewarray(CD_int.arrayType(2), 2), (Gen.Make) e -> e.c.iconst_1().anewarray(CD_Integer), (Gen.Make) e -> e.c.iconst_1().iconst_1().multianewarray(CD_String.arrayType(2), 2),
      (Gen.Make) e -> e.c.new_(CD_Object).dup().invokespecial(CD_Object, "<init>", MTD_void), (Gen.Make) e -> e.c.new_(ClassDesc.of("java.util.ArrayList")).dup().invokespecial(ClassDesc.of("java.util.ArrayList"), "<init>", MTD_void), (Gen.Make) e -> e.c.ldc(CD_String)};
  }

  // ---- fields ----

  static void fields() {
    String[] ts = {"Z", "B", "C", "S", "I", "J", "F", "D", STR, "[I"};
    for (String t : ts) for (boolean isVolatile : new boolean[] {false, true}) for (boolean isStatic : new boolean[] {false, true}) {
      String l = loadable(t); TypeKind k = kind(l.charAt(0)); ClassDesc td = ClassDesc.ofDescriptor(t);
      ClassDesc self = g.nextName("field"), holder = ClassDesc.of(self.packageName(), self.displayName() + "$H"), sub = ClassDesc.of(self.packageName(), self.displayName() + "$G");
      int flags = (isStatic ? 8 : 0) | (isVolatile ? 0x40 : 0);
      byte[] h = Gen.cls(holder, CD_Object, 0x21, b -> { Gen.init(b, CD_Object); b.withField("before", CD_byte, isStatic ? 8 : 0); b.withField("f", td, flags); b.withField("after", CD_byte, isStatic ? 8 : 0); });
      byte[] s = Gen.cls(sub, holder, 0x21, b -> Gen.init(b, holder));
      Object[] vs = t.equals("[I") ? new Object[] {null, array("I", 2)} : values(t);
      String what = (isVolatile ? "volatile " : "") + t;
      if (isStatic) g.add("field", "putstatic and getstatic " + what, "(" + (l.length() > 1 ? OBJ : l) + ")J", e -> {
        e.sum(4); e.c.loadLocal(k, 0); if (l.length() > 1) e.c.checkcast(td); e.c.putstatic(holder, "f", td).getstatic(holder, "f", td); e.eat(k); e.c.getstatic(sub, "f", td); e.eat(k); e.c.getstatic(holder, "before", CD_byte); e.eat(I); e.c.getstatic(holder, "after", CD_byte); e.eat(I); e.retSum();
      }, Gen.each(vs), Gen.Opt.of().locals(6).with("H", h).with("G", s));
      else g.add("field", "putfield and getfield " + what, "(" + OBJ + (l.length() > 1 ? OBJ : l) + ")J", e -> {
        e.sum(4); e.c.aload(0).checkcast(holder).loadLocal(k, 1); if (l.length() > 1) e.c.checkcast(td); e.c.putfield(holder, "f", td).aload(0).checkcast(sub).getfield(sub, "f", td); e.eat(k);
        e.c.aload(0).checkcast(holder).getfield(holder, "before", CD_byte); e.eat(I); e.c.aload(0).checkcast(holder).getfield(holder, "after", CD_byte); e.eat(I); e.retSum();
      }, Gen.pairs(new Object[] {(Gen.Make) e -> e.c.new_(sub).dup().invokespecial(sub, "<init>", MTD_void), null}, vs), Gen.Opt.of().locals(6).with("H", h).with("G", s));
      if (!isStatic) g.add("field", "getfield of null " + what, "(" + OBJ + ")" + (l.length() > 1 ? OBJ : l), e -> { e.c.aload(0).checkcast(holder).getfield(holder, "f", td); e.ret(k); }, Gen.each((Object) null), Gen.Opt.of().with("H", h).with("G", s));
    }
    // What does not fit: the wrong kind of field, none, no right to it, a final one.
    for (String how : new String[] {"getstatic of an instance field", "getfield of a static field", "putstatic of an instance field", "putfield of a static field", "getstatic of no field", "getfield of another type", "getstatic of a private field", "getfield of a private field", "putstatic of a final field", "putfield of a final field", "getstatic whose class fails to start", "getstatic of an interface", "getstatic of a missing class"}) {
      ClassDesc self = g.nextName("fieldx"), holder = ClassDesc.of("b", self.displayName() + "$H"), itf = ClassDesc.of("b", self.displayName() + "$T");
      byte[] h = Gen.cls(holder, CD_Object, 0x21, b -> {
        b.withInterfaceSymbols(itf);
        Gen.init(b, CD_Object); b.withField("i", CD_int, 1); b.withField("s", CD_int, 9); b.withField("pi", CD_int, 2); b.withField("ps", CD_int, 10); b.withField("fi", CD_int, 0x11); b.withField("fs", CD_int, 0x19);
        if (how.contains("fails")) b.withMethodBody("<clinit>", MTD_void, 8, c -> c.iconst_1().iconst_0().idiv().putstatic(holder, "s", CD_int).return_());
      });
      byte[] t = Gen.cls(itf, CD_Object, 0x601, b -> { b.withField("K", CD_int, 0x19); b.withMethodBody("<clinit>", MTD_void, 8, c -> c.bipush(9).invokestatic(Gen.S, "next", MethodTypeDesc.of(CD_int, CD_int)).putstatic(itf, "K", CD_int).return_()); });
      g.add("fieldx", how, "()I", e -> {
        boolean isPut = how.startsWith("put"), isStatic = how.contains("static of") || how.contains("static whose");
        String name = how.contains("an instance") ? "i" : how.contains("a static") ? "s" : how.contains("no field") ? "none" : how.contains("private") ? isStatic ? "ps" : "pi" : how.contains("final") ? isStatic ? "fs" : "fi" : how.contains("interface") ? "K" : how.contains("another") ? "i" : "s";
        ClassDesc type = how.contains("another") ? CD_long : CD_int, of = how.contains("missing") ? ClassDesc.of("b.Nowhere") : holder;
        e.push(3); e.c.invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_int));
        if (!isStatic) e.c.new_(holder).dup().invokespecial(holder, "<init>", MTD_void);
        if (isPut) { e.push(5); if (isStatic) e.c.putstatic(of, name, type); else e.c.putfield(of, name, type); e.c.iconst_0(); }
        else if (isStatic) e.c.getstatic(of, name, type); else e.c.getfield(of, name, type);
        if (type.equals(CD_long)) e.c.l2i();
        e.ret(I);
      }, Gen.one(new Object[0]), Gen.Opt.of().with("H", h).with("T", t));
    }
  }

  static void casts() {
    String[] targets = {"java/lang/Object", "java/lang/String", "java/lang/Number", "java/lang/Integer", "java/lang/Comparable", "java/lang/Runnable", "java/lang/Cloneable", "java/io/Serializable", "java/util/List", "java/lang/constant/Constable",
      "[I", "[J", "[Ljava/lang/Object;", "[Ljava/lang/Number;", "[Ljava/lang/Comparable;", "[[Ljava/lang/Object;", "[[I", "[Ljava/lang/Cloneable;", "b/Nowhere", "[Lb/Nowhere;", "java/lang/StringLatin1"};
    Object[] things = things();
    for (String t : targets) {
      ClassDesc d = ClassDesc.ofInternalName(t.startsWith("[") ? "x" : t); ClassDesc of = t.startsWith("[") ? ClassDesc.ofDescriptor(t) : d;
      g.add("cast", "checkcast " + t, "(" + OBJ + ")" + OBJ, e -> { e.c.aload(0).checkcast(of); e.ret(A); }, Gen.each(things));
      g.add("cast", "instanceof " + t, "(" + OBJ + ")I", e -> { e.c.aload(0).instanceOf(of); e.ret(I); }, Gen.each(things));
      // Only null at first, so that the class is not looked up when the code is made.
      for (int i : new int[] {1, 2, 4, 6}) g.add("cast", "checkcast and instanceof " + t + ", null first, then thing " + i, "(" + OBJ + ")I", e -> {
        Label head = e.c.newLabel(), out = e.c.newLabel(), some = e.c.newLabel();
        e.c.iconst_0().istore(1).iconst_0().istore(2).labelBinding(head).iload(1).bipush(90).if_icmpge(out).iload(1).bipush(80).if_icmpge(some).aconst_null();
        Label go = e.c.newLabel(), no = e.c.newLabel(); e.c.goto_(go).labelBinding(some).aload(0).labelBinding(go).dup().instanceOf(of).iload(2).iadd().istore(2).checkcast(of).ifnull(no).iinc(2, 100);
        e.c.labelBinding(no).iinc(1, 1).goto_(head).labelBinding(out).iload(2); e.ret(I);
      }, Gen.one(things[i]), Gen.Opt.of().locals(2));
    }
    for (String t : new String[] {"java/util/AbstractList", "java/lang/Runnable", "b/Nowhere", "java/lang/StringLatin1", "java/util/ArrayList"}) g.add("cast", "new " + t, "()" + OBJ, e -> { ClassDesc d = ClassDesc.ofInternalName(t); e.c.new_(d).dup().invokespecial(d, "<init>", MTD_void); e.ret(A); }, Gen.one(new Object[0]));
  }

  // ---- monitors ----

  static void monitors() {
    Gen.Make fresh = e -> e.c.new_(CD_Object).dup().invokespecial(CD_Object, "<init>", MTD_void);
    // N: enter on 0, n: exit on it; M, m: the same on 1; h: whether it is held; t: throws; c: a call; g: a collection.
    for (String p : new String[] {"Nhnh", "NNhnhnh", "NMhnmh", "NMmnh", "NMnmh", "Nh", "NNnh", "n", "Nnn", "Nm", "NMn", "Nt", "Nct", "Nchnh", "Nghnh", "NMNMNMhmnmnmnh", "NMcgmnh", "NNNNNNNNNNnnnnnnnnnnh", "NnNnNnNnh", "M", "t", "NnMmNMmnh"}) {
      for (boolean isSync : new boolean[] {false, true}) g.add("monitor", p + (isSync ? " in a synchronized method" : ""), "(" + OBJ + OBJ + ")I", e -> {
        int n = 2; e.c.iconst_1().istore(n);
        for (char c : p.toCharArray()) switch (c) {
          case 'N' -> e.c.aload(0).monitorenter(); case 'n' -> e.c.aload(0).monitorexit(); case 'M' -> e.c.aload(1).monitorenter(); case 'm' -> e.c.aload(1).monitorexit();
          case 'h' -> e.c.iload(n).iconst_2().imul().aload(0).invokestatic(ClassDesc.of("java.lang.Thread"), "holdsLock", MethodTypeDesc.of(CD_boolean, CD_Object)).iadd().istore(n);
          case 'c' -> { e.c.iload(n); e.far(); e.c.pop(); }
          case 'g' -> e.c.bipush(100).newarray(TypeKind.INT).pop();
          default -> e.c.iconst_1().iconst_0().idiv().pop();
        }
        e.c.iload(n); e.ret(I);
      }, List.of(new Object[] {fresh, fresh}, new Object[] {fresh, null}, new Object[] {null, fresh}, new Object[] {"lock of " + p + isSync, fresh}), with(Gen.Opt.of().locals(1).no("L"), isSync ? 0x29 : 9));
    }
    // The same object twice; a handler that gives the monitor back, as javac writes it; a loop that takes one more each round.
    g.add("monitor", "one object under two names", "(" + OBJ + ")I", e -> { e.c.aload(0).astore(1).aload(0).monitorenter().aload(1).monitorenter().aload(0).monitorexit().aload(1).monitorexit().aload(0).invokestatic(ClassDesc.of("java.lang.Thread"), "holdsLock", MethodTypeDesc.of(CD_boolean, CD_Object)); e.ret(I); }, Gen.each(fresh, "x", null), Gen.Opt.of().locals(1));
    g.add("monitor", "a synchronized block that throws", "(" + OBJ + "I)I", e -> {
      Label from = e.c.newLabel(), to = e.c.newLabel(), h = e.c.newLabel(), hto = e.c.newLabel();
      e.c.aload(0).dup().astore(2).monitorenter().labelBinding(from).bipush(100).iload(1).idiv().aload(2).monitorexit(); e.ret(I);
      e.c.labelBinding(to).labelBinding(h).astore(3).aload(2).monitorexit().labelBinding(hto).aload(0).invokestatic(ClassDesc.of("java.lang.Thread"), "holdsLock", MethodTypeDesc.of(CD_boolean, CD_Object)).invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_int)).aload(3).athrow();
      e.c.exceptionCatchAll(from, to, h).exceptionCatchAll(h, hto, h);
    }, Gen.pairs(new Object[] {fresh, "y", null}, new Object[] {0, 7}), Gen.Opt.of().locals(2).no("L"));
    g.add("monitor", "a loop that takes 40 and gives them back", "(" + OBJ + ")I", e -> {
      Label a = e.c.newLabel(), b = e.c.newLabel(), c = e.c.newLabel(), d = e.c.newLabel();
      e.c.iconst_0().istore(1).labelBinding(a).iload(1).bipush(40).if_icmpge(b).aload(0).monitorenter().iinc(1, 1).goto_(a).labelBinding(b).labelBinding(c).iload(1).ifle(d).aload(0).monitorexit().iinc(1, -1).goto_(c).labelBinding(d).aload(0).invokestatic(ClassDesc.of("java.lang.Thread"), "holdsLock", MethodTypeDesc.of(CD_boolean, CD_Object)); e.ret(I);
    }, Gen.each(fresh, "z"), Gen.Opt.of().locals(1));
  }
  static Gen.Opt with(Gen.Opt o, int access) { o.access = access; return o; }

  // ---- methods that the compiler writes itself, called with each edge ----

  static void intrinsics() {
    String[][] m = {{"java.lang.Math", "sqrt", "(D)D"}, {"java.lang.StrictMath", "sqrt", "(D)D"}, {"java.lang.Math", "abs", "(D)D"}, {"java.lang.Math", "abs", "(F)F"}, {"java.lang.Math", "abs", "(I)I"}, {"java.lang.Math", "abs", "(J)J"}, {"java.lang.Math", "ceil", "(D)D"}, {"java.lang.Math", "floor", "(D)D"}, {"java.lang.Math", "rint", "(D)D"},
      {"java.lang.StrictMath", "ceil", "(D)D"}, {"java.lang.StrictMath", "floor", "(D)D"}, {"java.lang.StrictMath", "rint", "(D)D"}, {"java.lang.Integer", "numberOfLeadingZeros", "(I)I"}, {"java.lang.Integer", "numberOfTrailingZeros", "(I)I"}, {"java.lang.Integer", "bitCount", "(I)I"}, {"java.lang.Long", "numberOfLeadingZeros", "(J)I"},
      {"java.lang.Long", "numberOfTrailingZeros", "(J)I"}, {"java.lang.Long", "bitCount", "(J)I"}, {"java.lang.Float", "floatToRawIntBits", "(F)I"}, {"java.lang.Float", "floatToIntBits", "(F)I"}, {"java.lang.Double", "doubleToRawLongBits", "(D)J"}, {"java.lang.Double", "doubleToLongBits", "(D)J"}, {"java.lang.Math", "round", "(D)J"}, {"java.lang.Math", "round", "(F)I"},
      {"java.lang.Integer", "reverseBytes", "(I)I"}, {"java.lang.Integer", "reverse", "(I)I"}, {"java.lang.Long", "reverseBytes", "(J)J"}, {"java.lang.Long", "reverse", "(J)J"}, {"java.lang.Math", "signum", "(D)D"}, {"java.lang.Math", "signum", "(F)F"}, {"java.lang.Math", "ulp", "(D)D"}, {"java.lang.Math", "getExponent", "(D)I"}, {"java.lang.Float", "floatToFloat16", "(F)S"},
      {"java.lang.Math", "nextUp", "(D)D"}, {"java.lang.Double", "isInfinite", "(D)Z"}, {"java.lang.Float", "isFinite", "(F)Z"}};
    for (String[] x : m) { char k = x[2].charAt(1), r = x[2].charAt(3); g.add("intrinsic", x[0] + "." + x[1] + x[2], "(" + k + ")" + loadable("" + r), e -> { e.c.loadLocal(kind(k), 0); e.call(ClassDesc.of(x[0]), x[1], x[2]); e.ret(kind(loadable("" + r).charAt(0))); }, Gen.each(edges(k))); }
    String[][] two = {{"java.lang.Math", "min", "(DD)D"}, {"java.lang.Math", "max", "(DD)D"}, {"java.lang.Math", "min", "(FF)F"}, {"java.lang.Math", "max", "(FF)F"}, {"java.lang.Math", "addExact", "(II)I"}, {"java.lang.Math", "multiplyExact", "(JJ)J"}, {"java.lang.Math", "multiplyHigh", "(JJ)J"}, {"java.lang.Math", "unsignedMultiplyHigh", "(JJ)J"}, {"java.lang.Integer", "divideUnsigned", "(II)I"}, {"java.lang.Integer", "remainderUnsigned", "(II)I"},
      {"java.lang.Long", "divideUnsigned", "(JJ)J"}, {"java.lang.Long", "remainderUnsigned", "(JJ)J"}, {"java.lang.Integer", "compareUnsigned", "(II)I"}, {"java.lang.Long", "compareUnsigned", "(JJ)I"}, {"java.lang.Integer", "rotateLeft", "(II)I"}, {"java.lang.Integer", "compress", "(II)I"}, {"java.lang.Long", "expand", "(JJ)J"}, {"java.lang.Math", "copySign", "(DD)D"}, {"java.lang.Math", "floorMod", "(II)I"}, {"java.lang.Math", "floorDiv", "(JJ)J"}, {"java.lang.Math", "IEEEremainder", "(DD)D"}};
    for (String[] x : two) { char k = x[2].charAt(1), r = x[2].charAt(4); g.add("intrinsic", x[0] + "." + x[1] + x[2], x[2], e -> { e.c.loadLocal(kind(k), 0).loadLocal(kind(k), kind(k).slotSize()); e.call(ClassDesc.of(x[0]), x[1], x[2]); e.ret(kind(r)); }, few(Gen.pairs(edges(k), edges(k)), 4)); }
    String ints = "[I", copy = "(" + OBJ + "I" + OBJ + "II)V";
    String[] kinds = {"Z", "B", "C", "S", "I", "J", "F", "D", STR};
    Object[][] ranges = {{0, 0, 5}, {0, 2, 6}, {2, 0, 6}, {0, 0, 0}, {8, 0, 0}, {9, 0, 0}, {0, 0, 9}, {-1, 0, 1}, {0, -1, 1}, {0, 0, -1}, {7, 7, 1}, {Integer.MAX_VALUE, 1, 2}, {1, Integer.MAX_VALUE, Integer.MAX_VALUE}};
    for (String t : kinds) {
      List<Object[]> v = new ArrayList<>(); for (Object[] r : ranges) v.add(r);
      g.add("copy", "System.arraycopy within " + t, "(III)" + OBJ, e -> { array(t, 8).push(e); e.c.astore(3).aload(3).iload(0).aload(3).iload(1).iload(2); e.call(ClassDesc.of("java.lang.System"), "arraycopy", copy); e.c.aload(3); e.ret(A); }, v, Gen.Opt.of().locals(1));
    }
    Object[] th = things();
    g.add("copy", "System.arraycopy between any two", "(" + OBJ + OBJ + ")" + OBJ, e -> { e.c.aload(0).iconst_0().aload(1).iconst_0().iconst_1(); e.call(ClassDesc.of("java.lang.System"), "arraycopy", copy); e.c.aload(1); e.ret(A); }, Gen.pairs(th, th));
    // An array of objects where some fit: those before the first that does not are copied.
    g.add("copy", "System.arraycopy that stops halfway", "()" + OBJ, e -> {
      Label from = e.c.newLabel(), to = e.c.newLabel(), h = e.c.newLabel();
      e.c.iconst_4().anewarray(CD_Object).astore(0).iconst_4().anewarray(CD_String).astore(1).aload(0).iconst_0().ldc("a").aastore().aload(0).iconst_1().ldc("b").aastore().aload(0).iconst_2().iconst_5().invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int)).aastore();
      e.c.labelBinding(from).aload(0).iconst_0().aload(1).iconst_0().iconst_4(); e.call(ClassDesc.of("java.lang.System"), "arraycopy", copy); e.c.labelBinding(to).aload(1); e.ret(A);
      e.c.labelBinding(h).invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_Object)).aload(1); e.ret(A); e.c.exceptionCatchAll(from, to, h);
    }, Gen.one(new Object[0]), Gen.Opt.of().locals(2));
    // Methods of every object, and of classes.
    Object[] all = new Object[th.length + 3]; System.arraycopy(th, 0, all, 0, th.length);
    all[th.length] = CD_int; all[th.length + 1] = CD_List; all[th.length + 2] = CD_Object;
    all[th.length] = (Gen.Make) e -> e.c.getstatic(CD_Integer, "TYPE", CD_Class);
    ClassDesc K = CD_Class, O = CD_Object;
    g.add("object", "getClass", "(" + OBJ + ")" + OBJ, e -> { e.c.aload(0).invokevirtual(O, "getClass", MethodTypeDesc.of(K)); e.ret(A); }, Gen.each(all));
    g.add("object", "identityHashCode stays and is that of hashCode", "(" + OBJ + ")I", e -> { ClassDesc sys = ClassDesc.of("java.lang.System"); e.c.aload(0).invokestatic(sys, "identityHashCode", MethodTypeDesc.of(CD_int, O)).aload(0).invokestatic(sys, "identityHashCode", MethodTypeDesc.of(CD_int, O)).isub(); e.ret(I); }, Gen.each(all));
    for (String n : new String[] {"getSuperclass", "getComponentType"}) g.add("object", "Class." + n, "(" + OBJ + ")" + OBJ, e -> { e.c.aload(0).invokevirtual(O, "getClass", MethodTypeDesc.of(K)).invokevirtual(K, n, MethodTypeDesc.of(K)); e.ret(A); }, Gen.each(all));
    for (String n : new String[] {"isArray", "isInterface", "isPrimitive", "isHidden", "isRecord"}) g.add("object", "Class." + n, "(" + OBJ + ")I", e -> { e.c.aload(0).checkcast(K).invokevirtual(K, n, MethodTypeDesc.of(CD_boolean)); e.ret(I); }, Gen.each(all[th.length], all[th.length + 1], CD_Object, CD_int.arrayType()));
    g.add("object", "Class.isInstance", "(" + OBJ + OBJ + ")I", e -> { e.c.aload(0).checkcast(K).aload(1).invokevirtual(K, "isInstance", MethodTypeDesc.of(CD_boolean, O)); e.ret(I); }, Gen.pairs(new Object[] {all[th.length], CD_List, CD_Object, CD_int.arrayType(), CD_Object.arrayType(), null}, all));
    g.add("object", "Class.isAssignableFrom", "(" + OBJ + OBJ + ")I", e -> { e.c.aload(0).checkcast(K).aload(1).checkcast(K).invokevirtual(K, "isAssignableFrom", MethodTypeDesc.of(CD_boolean, K)); e.ret(I); }, Gen.pairs(new Object[] {all[th.length], CD_List, CD_Object, CD_int.arrayType(), CD_Object.arrayType(), null}, new Object[] {all[th.length], CD_List, CD_Object, CD_int.arrayType(), CD_String.arrayType(), null}));
    g.add("object", "clone of arrays", "(" + OBJ + ")" + OBJ, e -> { Label no = e.c.newLabel(); e.c.aload(0).instanceOf(CD_int.arrayType()).ifeq(no).aload(0).checkcast(CD_int.arrayType()).invokevirtual(CD_int.arrayType(), "clone", MethodTypeDesc.of(O)); e.ret(A); e.c.labelBinding(no).aload(0).checkcast(CD_Object.arrayType()).invokevirtual(CD_Object.arrayType(), "clone", MethodTypeDesc.of(O)); e.ret(A); }, Gen.each(all));
  }
}
