import java.lang.classfile.*;
import java.lang.classfile.constantpool.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.lang.invoke.VarHandle;
import java.util.*;

import static java.lang.constant.ConstantDescs.*;

/** Each way to call on each kind of target, arguments and results of each type, call sites with many classes, method handles, VarHandles, invokedynamic. */
final class Calls {
  static final TypeKind I = Gen.I, J = Gen.J, F = Gen.F, D = Gen.D, A = Gen.A;
  static final String OBJ = Ops.OBJ;
  static final ClassDesc CD_Lookup = CD_MethodHandles_Lookup;
  static Gen g;
  static void all(Gen gen) { g = gen; targets(); receivers(); results(); handles(); varHandles(); dynamic(); overflow(); }
  static CodeBuilder make(CodeBuilder c, ClassDesc d) { return c.new_(d).dup().invokespecial(d, "<init>", MTD_void); }
  static final MethodTypeDesc INT = MethodTypeDesc.of(CD_int), INT_INT = MethodTypeDesc.of(CD_int, CD_int);

  /** The classes that the targets are in, for a case of its own each time, so that none is started or resolved before. */
  static Gen.Opt world(ClassDesc self) {
    ClassDesc p = sub(self, "P"), q = sub(self, "Q"), i1 = sub(self, "I1"), i2 = sub(self, "I2"), both = sub(self, "Both"), abs = sub(self, "Abs"), lazy = sub(self, "Lazy"), bad = sub(self, "Bad"), hide = sub(self, "Hide"), hid = sub(self, "Hid"), solved = sub(self, "Solved");
    Gen.Opt o = Gen.Opt.of();
    int pub = ClassFile.ACC_PUBLIC, st = ClassFile.ACC_STATIC;
    o.with("I1", Gen.cls(i1, CD_Object, 0x601, b -> {
      b.withMethodBody("def", INT_INT, pub, c -> c.iload(1).bipush(10).iadd().ireturn());
      b.withMethodBody("clash", INT_INT, pub, c -> c.iconst_1().ireturn());
      b.withMethod("abs", INT_INT, pub | 0x400, m -> { });
      b.withMethod("missing", INT_INT, pub | 0x400, m -> { });
      b.withMethodBody("priv", INT_INT, 2, c -> c.iload(1).bipush(20).iadd().ireturn());
      b.withMethodBody("stat", INT_INT, pub | st, c -> c.iload(0).bipush(30).iadd().ireturn());
      b.withMethodBody("callPriv", MethodTypeDesc.of(CD_int, i1, CD_int), pub | st, c -> c.aload(0).iload(1).invokeinterface(i1, "priv", INT_INT).ireturn());
    }));
    o.with("I2", Gen.cls(i2, CD_Object, 0x601, b -> b.withMethodBody("clash", INT_INT, pub, c -> c.iconst_2().ireturn())));
    o.with("P", Gen.cls(p, CD_Object, 0x21, b -> {
      b.withInterfaceSymbols(i1); Gen.init(b, CD_Object); b.withField("n", CD_int, 1);
      b.withMethodBody("virt", INT_INT, pub, c -> c.iload(1).iconst_1().iadd().ireturn());
      b.withMethodBody("fin", INT_INT, pub | 0x10, c -> c.iload(1).iconst_2().iadd().ireturn());
      b.withMethodBody("priv", INT_INT, 2, c -> c.iload(1).iconst_3().iadd().ireturn());
      b.withMethodBody("pack", INT_INT, 0, c -> c.iload(1).iconst_4().iadd().ireturn());
      b.withMethodBody("stat", INT_INT, pub | st, c -> c.iload(0).iconst_5().iadd().ireturn());
      b.withMethodBody("pstat", INT_INT, 2 | st, c -> c.iload(0).ireturn());
      b.withMethodBody("sync", INT_INT, pub | 0x20, c -> c.iload(1).bipush(6).iadd().ireturn());
      b.withMethodBody("abs", INT_INT, pub, c -> c.iload(1).bipush(7).iadd().ireturn());
      b.withMethodBody("toString", MethodTypeDesc.of(CD_String), pub, c -> c.ldc("a P").areturn());
      b.withMethodBody("fail", INT_INT, pub, c -> c.iload(1).iload(1).iconst_0().idiv().iadd().ireturn());
      b.withMethod("nat", INT_INT, pub | 0x100, m -> { });
    }));
    o.with("Q", Gen.cls(q, p, 0x21, b -> {
      Gen.init(b, p);
      b.withMethodBody("virt", INT_INT, pub, c -> c.aload(0).iload(1).invokespecial(p, "virt", INT_INT).bipush(100).imul().ireturn());
      b.withMethodBody("def", INT_INT, pub, c -> c.aload(0).iload(1).invokespecial(p, "def", INT_INT).bipush(100).imul().ireturn());
      // One entry of the constants for a call that looks at the class and for one that does not.
      b.withMethodBody("shared", INT_INT, pub, c -> c.aload(0).iload(1).invokevirtual(p, "virt", INT_INT).aload(0).iload(1).invokespecial(p, "virt", INT_INT).bipush(10).imul().iadd().aload(0).iload(1).invokevirtual(p, "virt", INT_INT).iadd().ireturn());
      b.withMethodBody("shared2", INT_INT, pub, c -> c.aload(0).iload(1).invokespecial(p, "virt", INT_INT).aload(0).iload(1).invokevirtual(p, "virt", INT_INT).bipush(10).imul().iadd().aload(0).iload(1).invokespecial(p, "virt", INT_INT).iadd().ireturn());
      b.withMethodBody("sharedf", INT_INT, pub, c -> c.aload(0).iload(1).invokespecial(p, "fin", INT_INT).aload(0).iload(1).invokevirtual(p, "fin", INT_INT).bipush(10).imul().iadd().ireturn());
    }));
    o.with("Solved", Gen.cls(solved, CD_Object, 0x21, b -> {
      b.withInterfaceSymbols(i1, i2); Gen.init(b, CD_Object);
      b.withMethodBody("clash", INT_INT, pub, c -> c.aload(0).iload(1).invokespecial(i1, "clash", INT_INT, true).bipush(10).imul().aload(0).iload(1).invokespecial(i2, "clash", INT_INT, true).iadd().ireturn());
    }));
    o.with("Both", Gen.cls(both, CD_Object, 0x21, b -> { b.withInterfaceSymbols(i1, i2); Gen.init(b, CD_Object); }));
    o.with("Hide", Gen.cls(hide, CD_Object, 0x21, b -> { b.withInterfaceSymbols(i1); Gen.init(b, CD_Object); b.withMethodBody("abs", INT_INT, 4, c -> c.iconst_1().ireturn()); }));
    o.with("Abs", Gen.cls(abs, p, 0x421, b -> { Gen.init(b, p); b.withMethod("virt", INT_INT, pub | 0x400, m -> { }); b.withMethodBody("up", INT_INT, pub, c -> c.aload(0).iload(1).invokespecial(abs, "virt", INT_INT).ireturn()); }));
    // A class that should have what its parent left open, and has not.
    o.with("Hid", Gen.cls(hid, abs, 0x21, b -> Gen.init(b, abs)));
    o.with("Lazy", Gen.cls(lazy, CD_Object, 0x21, b -> {
      Gen.init(b, CD_Object); b.withField("made", CD_int, st);
      b.withMethodBody("<clinit>", MTD_void, st, c -> c.bipush(41).invokestatic(Gen.S, "next", INT_INT).putstatic(lazy, "made", CD_int).iconst_3().invokestatic(lazy, "stat", INT_INT).pop().return_());
      b.withMethodBody("stat", INT_INT, pub | st, c -> c.iload(0).getstatic(lazy, "made", CD_int).iadd().ireturn());
    }));
    o.with("Bad", Gen.cls(bad, CD_Object, 0x21, b -> {
      Gen.init(b, CD_Object); b.withField("f", CD_int, pub | st);
      b.withMethodBody("<clinit>", MTD_void, st, c -> c.bipush(7).invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_int)).iconst_1().iconst_0().idiv().putstatic(bad, "f", CD_int).return_());
      b.withMethodBody("stat", INT_INT, pub | st, c -> c.iload(0).ireturn());
    }));
    return o;
  }
  static ClassDesc sub(ClassDesc self, String key) { return ClassDesc.of("b", self.displayName() + "$" + key); }

  interface Site { void call(CodeBuilder c, Map<String, ClassDesc> k); }
  static void targets() {
    Map<String, Site> sites = new LinkedHashMap<>();
    String[] receivers = {"P", "Q", "Hid", "null"};
    for (String r : receivers) {
      Site on = (c, k) -> { if (r.equals("null")) c.aconst_null().checkcast(k.get("P")); else make(c, k.get(r)); c.iload(0); };
      for (String m : new String[] {"virt", "fin", "priv", "pack", "sync", "abs", "def", "fail", "nat", "none", "stat"}) {
        sites.put("invokevirtual " + m + " on " + r, (c, k) -> { on.call(c, k); c.invokevirtual(k.get("P"), m, INT_INT); });
      }
      for (String m : new String[] {"abs", "def", "clash", "missing", "priv", "stat", "none"}) sites.put("invokeinterface " + m + " on " + r, (c, k) -> { on.call(c, k); c.invokeinterface(k.get("I1"), m, INT_INT); });
      sites.put("invokeinterface toString on " + r, (c, k) -> { on.call(c, k); c.pop().invokeinterface(k.get("I1"), "toString", MethodTypeDesc.of(CD_String)).invokevirtual(CD_String, "length", INT); });
      sites.put("invokevirtual toString on " + r, (c, k) -> { on.call(c, k); c.pop().invokevirtual(CD_Object, "toString", MethodTypeDesc.of(CD_String)).invokevirtual(CD_String, "length", INT); });
      sites.put("a private interface method on " + r, (c, k) -> { on.call(c, k); c.invokestatic(k.get("I1"), "callPriv", MethodTypeDesc.of(CD_int, k.get("I1"), CD_int), true); });
      sites.put("invokestatic of an instance method, " + r, (c, k) -> { on.call(c, k); c.swap().pop().invokestatic(k.get("P"), "virt", INT_INT); });
    }
    for (String m : new String[] {"shared", "shared2", "sharedf"}) sites.put("one constant for invokevirtual and invokespecial, " + m, (c, k) -> { make(c, k.get("Q")).iload(0).invokevirtual(k.get("Q"), m, INT_INT); });
    for (String r : new String[] {"Both", "Solved", "Hide"}) for (String m : new String[] {"clash", "def", "abs", "missing"}) {
      sites.put("invokeinterface " + m + " on " + r, (c, k) -> { make(c, k.get(r)).iload(0).invokeinterface(k.get("I1"), m, INT_INT); });
      sites.put("invokevirtual " + m + " on " + r, (c, k) -> { make(c, k.get(r)).iload(0).invokevirtual(k.get(r), m, INT_INT); });
    }
    sites.put("invokeinterface on a class that has not the interface", (c, k) -> { make(c, CD_Object).iload(0).invokeinterface(k.get("I1"), "abs", INT_INT); });
    sites.put("invokeinterface of a default on a class that has not the interface", (c, k) -> { c.ldc("s").iload(0).invokeinterface(k.get("I1"), "def", INT_INT); });
    sites.put("invokeinterface toString on a class that has not the interface", (c, k) -> { c.ldc("str").invokeinterface(k.get("I1"), "toString", MethodTypeDesc.of(CD_String)).invokevirtual(CD_String, "length", INT); });
    sites.put("a private interface method on a class that has not the interface", (c, k) -> { c.ldc("str").iload(0).invokestatic(k.get("I1"), "callPriv", MethodTypeDesc.of(CD_int, k.get("I1"), CD_int), true); });
    sites.put("invokespecial of an abstract method", (c, k) -> { make(c, k.get("Hid")).iload(0).invokevirtual(k.get("Abs"), "up", INT_INT); });
    sites.put("invokestatic of a class not started", (c, k) -> c.iload(0).invokestatic(k.get("Lazy"), "stat", INT_INT));
    sites.put("invokestatic of a class whose start fails", (c, k) -> c.iload(0).invokestatic(k.get("Bad"), "stat", INT_INT));
    sites.put("getstatic of a class whose start fails", (c, k) -> c.getstatic(k.get("Bad"), "f", CD_int));
    sites.put("new of a class whose start fails", (c, k) -> make(c, k.get("Bad")).invokevirtual(CD_Object, "hashCode", INT));
    sites.put("new of an abstract class", (c, k) -> make(c, k.get("Abs")).invokevirtual(CD_Object, "hashCode", INT));
    sites.put("new of an interface", (c, k) -> make(c, k.get("I1")).invokevirtual(CD_Object, "hashCode", INT));
    sites.put("invokestatic", (c, k) -> c.iload(0).invokestatic(k.get("P"), "stat", INT_INT));
    sites.put("invokestatic of a private method", (c, k) -> c.iload(0).invokestatic(k.get("P"), "pstat", INT_INT));
    sites.put("invokestatic of an interface's method", (c, k) -> c.iload(0).invokestatic(k.get("I1"), "stat", INT_INT, true));
    sites.put("invokestatic of an interface's method as a class's", (c, k) -> c.iload(0).invokestatic(k.get("I1"), "stat", INT_INT, false));
    sites.put("invokestatic of a class's method as an interface's", (c, k) -> c.iload(0).invokestatic(k.get("P"), "stat", INT_INT, true));
    sites.put("invokevirtual of an interface's method", (c, k) -> make(c, k.get("P")).iload(0).invokevirtual(k.get("I1"), "def", INT_INT));
    sites.put("invokeinterface of a class's method", (c, k) -> make(c, k.get("P")).iload(0).invokeinterface(k.get("P"), "virt", INT_INT));
    sites.put("invokestatic of a missing method", (c, k) -> c.iload(0).invokestatic(k.get("P"), "none", INT_INT));
    sites.put("invokestatic of a missing class", (c, k) -> c.iload(0).invokestatic(ClassDesc.of("b.Nowhere"), "none", INT_INT));
    sites.put("invokestatic of a class one may not see", (c, k) -> c.ldc("x").invokestatic(ClassDesc.of("java.lang.StringLatin1"), "hashCode", MethodTypeDesc.of(CD_int, CD_String)));
    sites.put("invokevirtual of a protected method", (c, k) -> make(c, CD_Object).invokevirtual(CD_Object, "clone", MethodTypeDesc.of(CD_Object)).invokevirtual(CD_Object, "hashCode", INT));
    for (var s : sites.entrySet()) {
      ClassDesc self = g.nextName("call");
      Map<String, ClassDesc> k = new HashMap<>(); for (String x : new String[] {"P", "Q", "I1", "I2", "Both", "Abs", "Lazy", "Bad", "Hide", "Hid", "Solved"}) k.put(x, sub(self, x));
      // Without the verifier's word a class can be called on what it is not; that is why the receivers are typed as they are.
      g.add("call", s.getKey(), "(I)I", e -> { s.getValue().call(e.c, k); e.ret(I); }, Gen.each(5, -1), world(self));
    }
  }

  /** One call site with 1, 2, 3, 5 and 50 classes, most of them loaded after it was compiled. */
  static void receivers() {
    ClassDesc itf = g.shared("Shape", CD_Object, 0x601, b -> { b.withMethod("area", INT_INT, 0x401, m -> { }); b.withMethodBody("twice", INT_INT, 1, c -> c.aload(0).iload(1).invokeinterface(ClassDesc.of("b.KShape"), "area", INT_INT).iconst_2().imul().ireturn()); });
    ClassDesc base = g.shared("Base", CD_Object, 0x421, b -> { b.withInterfaceSymbols(itf); Gen.init(b, CD_Object); b.withMethodBody("area", INT_INT, 1, c -> c.iconst_m1().ireturn()); b.withMethodBody("same", INT_INT, 1, c -> c.iload(1).ireturn()); });
    int max = 50;
    for (int i = 0; i < max; i++) { int n = i; g.shared("Shape" + i, base, 0x21, b -> { b.withInterfaceSymbols(itf); Gen.init(b, base);
      if (n % 5 != 4) b.withMethodBody("area", INT_INT, 1, c -> c.iload(1).loadConstant(n * 7 + 1).imul().loadConstant(n).ixor().ireturn());  // some keep their parent's
      if (n % 7 == 3) b.withMethodBody("twice", INT_INT, 1, c -> { if (n == 3) c.iload(1).iconst_0().idiv().ireturn(); else c.iload(1).ireturn(); }); }); }
    for (int classes : new int[] {1, 2, 3, 4, 5, 50}) for (String how : new String[] {"interface", "virtual", "default", "handle"}) for (int rounds : new int[] {3, 400}) g.add("site", classes + " classes at a call through " + how + ", each " + rounds + " times", "(I)J", e -> {
      CodeBuilder c = e.c; e.sum(1); int i = 3, o = 4; Label head = c.newLabel(), out = c.newLabel(), from = c.newLabel(), to = c.newLabel(), h = c.newLabel(), join = c.newLabel();
      c.iconst_0().istore(i).labelBinding(head).iload(i).loadConstant(classes * rounds).if_icmpge(out);
      // First one class for long, then the next: a class turns up when the code is there.
      List<SwitchCase> cases = new ArrayList<>(); Label[] l = new Label[classes]; Label d = c.newLabel(), have = c.newLabel();
      for (int k = 0; k < classes; k++) cases.add(SwitchCase.of(k, l[k] = c.newLabel()));
      c.iload(i).loadConstant(rounds).idiv().tableswitch(0, classes - 1, d, cases).labelBinding(d);
      for (int k = 0; k < classes; k++) { c.labelBinding(l[k]); make(c, ClassDesc.of("b.KShape" + k)).astore(o).goto_w(have); }
      c.labelBinding(have).labelBinding(from).aload(o).iload(i).iload(0).iadd();
      switch (how) { case "interface" -> c.invokeinterface(itf, "area", INT_INT); case "virtual" -> c.invokevirtual(base, "area", INT_INT); case "default" -> c.invokeinterface(itf, "twice", INT_INT);
        default -> { c.istore(5).pop(); c.ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.INTERFACE_VIRTUAL, itf, "area", INT_INT)).aload(o).checkcast(itf).iload(5).invokevirtual(CD_MethodHandle, "invokeExact", MethodTypeDesc.of(CD_int, itf, CD_int)); } }
      e.eat(I); c.labelBinding(to).labelBinding(join).iinc(i, 1).goto_w(head);
      c.labelBinding(h); e.eat(A); c.goto_(join).labelBinding(out); e.retSum(); c.exceptionCatchAll(from, to, h);
    }, Gen.each(1, 1000), Gen.Opt.of().locals(7));
  }

  // ---- arguments and results of each type ----

  static void results() {
    String[] ts = {"Z", "B", "C", "S", "I", "J", "F", "D", "Ljava/lang/String;"};
    for (String t : ts) for (String how : new String[] {"invokestatic", "invokevirtual", "invokespecial", "invokeinterface", "synchronized", "handle", "reflection"}) {
      ClassDesc self = g.nextName("result"), of = sub(self, "R"), itf = sub(self, "T"), sup = sub(self, "S"); ClassDesc td = ClassDesc.ofDescriptor(t); String l = Ops.loadable(t); TypeKind k = Ops.kind(l.charAt(0));
      MethodTypeDesc mt = MethodTypeDesc.of(td, td, CD_int), wide = MethodTypeDesc.ofDescriptor("(" + l + "I)" + l);
      boolean stat = how.equals("invokestatic");
      java.util.function.Consumer<CodeBuilder> id = c -> c.loadLocal(k, stat ? 0 : 1).return_(k);
      int extra = how.equals("synchronized") ? 0x20 : 0;
      Gen.Opt o = Gen.Opt.of().locals(3)
        .with("T", Gen.cls(itf, CD_Object, 0x601, b -> { if (!stat) b.withMethod("id", mt, 0x401, m -> { }); }))
        .with("S", Gen.cls(sup, CD_Object, 0x21, b -> { Gen.init(b, CD_Object); b.withMethodBody("id", mt, stat ? 9 : 1 | extra, id); }))
        .with("R", Gen.cls(of, sup, 0x21, b -> { b.withInterfaceSymbols(itf); Gen.init(b, sup);
          if (how.equals("invokespecial")) b.withMethodBody("up", mt, 1, c -> c.aload(0).loadLocal(k, 1).iload(1 + k.slotSize()).invokespecial(sup, "id", mt).return_(k)); }));
      Object[] v = Ops.values(t);
      // The type says byte, the value is an int's: a call passes it as it is, a return cuts it.
      g.add("result", t + " through " + how, "(" + l + ")" + (k == I ? "I" : l.length() > 1 ? OBJ : l), e -> {
        CodeBuilder c = e.c;
        if (how.equals("handle")) { c.ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.VIRTUAL, sup, "id", mt)); make(c, sup).loadLocal(k, 0).iconst_1().invokevirtual(CD_MethodHandle, "invokeExact", mt.insertParameterTypes(0, sup)); e.ret(k); return; }
        if (how.equals("reflection")) {
          c.ldc(sup).ldc("id").iconst_2().anewarray(CD_Class).dup().iconst_0(); if (td.isPrimitive()) c.getstatic(box(td), "TYPE", CD_Class); else c.ldc(td); c.aastore().dup().iconst_1().getstatic(CD_Integer, "TYPE", CD_Class).aastore()
            .invokevirtual(CD_Class, "getMethod", MethodTypeDesc.ofDescriptor("(Ljava/lang/String;[Ljava/lang/Class;)Ljava/lang/reflect/Method;"));
          make(c, sup).iconst_2().anewarray(CD_Object).dup().iconst_0().loadLocal(k, 0); if (td.isPrimitive()) { cut(c, t); c.invokestatic(box(td), "valueOf", MethodTypeDesc.of(box(td), td)); } c.aastore().dup().iconst_1().iconst_1().invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int)).aastore()
            .invokevirtual(ClassDesc.of("java.lang.reflect.Method"), "invoke", MethodTypeDesc.ofDescriptor("(" + OBJ + "[" + OBJ + ")" + OBJ));
          if (td.isPrimitive()) c.checkcast(box(td)).invokevirtual(box(td), td.displayName() + "Value", MethodTypeDesc.of(td)); e.ret(k); return;
        }
        if (!stat) make(c, how.equals("invokespecial") || how.equals("invokeinterface") ? of : sup);
        c.loadLocal(k, 0).iconst_1();
        switch (how) { case "invokestatic" -> c.invokestatic(sup, "id", mt); case "invokespecial" -> c.invokevirtual(of, "up", mt); case "invokeinterface" -> c.invokeinterface(itf, "id", mt); default -> c.invokevirtual(sup, "id", mt); }
        e.ret(k);
      }, Gen.each(v), o);
    }
  }
  static void cut(CodeBuilder c, String t) { switch (t) { case "Z" -> c.iconst_1().iand(); case "B" -> c.i2b(); case "C" -> c.i2c(); case "S" -> c.i2s(); default -> { } } }
  static ClassDesc box(ClassDesc p) { return switch (p.descriptorString()) { case "Z" -> CD_Boolean; case "B" -> CD_Byte; case "C" -> CD_Character; case "S" -> CD_Short; case "I" -> CD_Integer; case "J" -> CD_Long; case "F" -> CD_Float; default -> CD_Double; }; }

  // ---- method handles ----

  static void handles() {
    DirectMethodHandleDesc parse = MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, CD_Integer, "parseInt", MethodTypeDesc.of(CD_int, CD_String));
    String[] sigs = {"(Ljava/lang/String;)I", "(Ljava/lang/String;)J", "(Ljava/lang/String;)V", "(Ljava/lang/String;)Ljava/lang/Integer;", "(Ljava/lang/String;)Ljava/lang/Object;", "(Ljava/lang/Object;)I", "()I", "(Ljava/lang/String;I)I", "(I)I", "(Ljava/lang/String;)Z", "(Ljava/lang/String;)Ljava/lang/String;", "(Ljava/lang/String;)D"};
    for (String how : new String[] {"invokeExact", "invoke"}) for (String s : sigs) {
      MethodTypeDesc mt = MethodTypeDesc.ofDescriptor(s); TypeKind r = TypeKind.from(mt.returnType()).asLoadable();
      g.add("handle", how + " of parseInt as " + s, "(" + OBJ + ")" + OBJ, e -> {
        CodeBuilder c = e.c; c.ldc(parse);
        for (ClassDesc p : mt.parameterList()) { if (p.equals(CD_int)) c.iconst_3(); else { c.aload(0); if (p.equals(CD_String)) c.checkcast(CD_String); } }
        c.invokevirtual(CD_MethodHandle, how, mt);
        switch (r) { case INT -> c.invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int)); case LONG -> c.invokestatic(CD_Long, "valueOf", MethodTypeDesc.of(CD_Long, CD_long)); case DOUBLE -> c.invokestatic(CD_Double, "valueOf", MethodTypeDesc.of(CD_Double, CD_double)); case VOID -> c.aconst_null(); default -> { } }
        e.ret(A);
      }, Gen.each("41", "no", null, 7));
    }
    g.add("handle", "invokeExact of null", "()I", e -> { e.c.aconst_null().checkcast(CD_MethodHandle).ldc("1").invokevirtual(CD_MethodHandle, "invokeExact", MethodTypeDesc.of(CD_int, CD_String)); e.ret(I); }, Gen.one(new Object[0]));
    g.add("handle", "invoke of null", "(I)I", e -> { e.c.aconst_null().checkcast(CD_MethodHandle).ldc("1").iload(0).i2l().invokevirtual(CD_MethodHandle, "invoke", MethodTypeDesc.of(CD_int, CD_String, CD_long)); e.ret(I); }, Gen.each(1));
    for (String m : new String[] {"get", "set", "compareAndSet", "getAndAdd"}) g.add("handle", "VarHandle." + m + " of null", "(I)I", e -> { e.c.ldc("x").astore(1).aconst_null().checkcast(CD_VarHandle).aload(1);
      switch (m) { case "get" -> e.c.invokevirtual(CD_VarHandle, m, MethodTypeDesc.of(CD_int, CD_String)); case "set" -> e.c.iload(0).invokevirtual(CD_VarHandle, m, MethodTypeDesc.of(CD_void, CD_String, CD_int)).iconst_0(); case "getAndAdd" -> e.c.iload(0).invokevirtual(CD_VarHandle, m, MethodTypeDesc.of(CD_int, CD_String, CD_int)); default -> e.c.iload(0).iload(0).invokevirtual(CD_VarHandle, m, MethodTypeDesc.of(CD_boolean, CD_String, CD_int, CD_int)); }
      e.ret(I); }, Gen.each(1), Gen.Opt.of().locals(1));
    // A handle of each kind.
    Map<String, Object[]> kinds = new LinkedHashMap<>();
    ClassDesc point = ClassDesc.of("java.awt.Point"), array = ClassDesc.of("java.util.ArrayList");
    kinds.put("a constructor", new Object[] {MethodHandleDesc.ofConstructor(array, CD_int), MethodTypeDesc.of(array, CD_int), (Gen.Body) e -> e.c.iload(0)});
    kinds.put("a virtual method", new Object[] {MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.VIRTUAL, CD_String, "charAt", MethodTypeDesc.of(CD_char, CD_int)), MethodTypeDesc.of(CD_char, CD_String, CD_int), (Gen.Body) e -> e.c.ldc("abcdef").iload(0)});
    kinds.put("a virtual method on null", new Object[] {MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.VIRTUAL, CD_Object, "hashCode", INT), MethodTypeDesc.of(CD_int, CD_Object), (Gen.Body) e -> e.c.aconst_null()});
    kinds.put("an interface method on null", new Object[] {MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.INTERFACE_VIRTUAL, CD_List, "size", INT), MethodTypeDesc.of(CD_int, CD_List), (Gen.Body) e -> e.c.aconst_null()});
    kinds.put("an interface method", new Object[] {MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.INTERFACE_VIRTUAL, CD_List, "get", MethodTypeDesc.of(CD_Object, CD_int)), MethodTypeDesc.of(CD_Object, CD_List, CD_int), (Gen.Body) e -> e.c.ldc("a").ldc("b").invokestatic(CD_List, "of", MethodTypeDesc.of(CD_List, CD_Object, CD_Object), true).iload(0)});
    kinds.put("a getter", new Object[] {MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.GETTER, point, "x", CD_int), MethodTypeDesc.of(CD_int, point), (Gen.Body) e -> e.c.new_(point).dup().iload(0).iconst_2().invokespecial(point, "<init>", MethodTypeDesc.of(CD_void, CD_int, CD_int))});
    kinds.put("a getter on null", new Object[] {MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.GETTER, point, "x", CD_int), MethodTypeDesc.of(CD_int, point), (Gen.Body) e -> e.c.aconst_null()});
    kinds.put("a setter on null", new Object[] {MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.SETTER, point, "x", CD_int), MethodTypeDesc.of(CD_void, point, CD_int), (Gen.Body) e -> e.c.aconst_null().iload(0)});
    kinds.put("a static getter", new Object[] {MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.STATIC_GETTER, CD_Integer, "MAX_VALUE", CD_int), INT, (Gen.Body) e -> { }});
    kinds.put("a static setter", new Object[] {MethodHandleDesc.ofField(DirectMethodHandleDesc.Kind.STATIC_SETTER, Gen.S, "l", CD_long), MethodTypeDesc.of(CD_void, CD_long), (Gen.Body) e -> e.c.iload(0).i2l()});
    for (var x : kinds.entrySet()) { MethodTypeDesc mt = (MethodTypeDesc) x.getValue()[1]; TypeKind r = TypeKind.from(mt.returnType()).asLoadable();
      g.add("handle", "invokeExact of " + x.getKey(), "(I)" + (r == V() ? "V" : r == A ? OBJ : "I"), e -> { e.c.ldc((ConstantDesc) x.getValue()[0]); ((Gen.Body) x.getValue()[2]).emit(e); e.c.invokevirtual(CD_MethodHandle, "invokeExact", mt); e.ret(r); }, Gen.each(0, 1, -1, 100)); }
    // Combinations of handles, made by the library.
    ClassDesc mhs = CD_MethodHandles;
    String mh = "Ljava/lang/invoke/MethodHandle;";
    g.add("handle", "a guard, with a test that changes", "(I)I", e -> {
      CodeBuilder c = e.c; ClassDesc self = e.self;
      c.ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self, "odd", MethodTypeDesc.of(CD_boolean, CD_int))).ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self, "a", INT_INT)).ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self, "b", INT_INT));
      e.call(mhs, "guardWithTest", "(" + mh + mh + mh + ")" + mh); c.iload(0).invokevirtual(CD_MethodHandle, "invokeExact", INT_INT); e.ret(I);
    }, Gen.each(1, 2, 3, 10), Gen.Opt.of().also(b -> { b.withMethodBody("odd", MethodTypeDesc.of(CD_boolean, CD_int), 9, c -> c.iload(0).ireturn()); b.withMethodBody("a", INT_INT, 9, c -> c.iload(0).bipush(100).iadd().ireturn()); b.withMethodBody("b", INT_INT, 9, c -> c.bipush(100).iload(0).iconst_2().isub().idiv().ireturn()); }));
  }
  static TypeKind V() { return Gen.V; }

  // ---- all 31 modes of a VarHandle, on fields, arrays and views of bytes ----

  static void varHandles() {
    record Place(String what, String type, ClassDesc[] at, Gen.Body handle, Gen.Body coordinates) {}
    String[] ts = {"Z", "B", "C", "S", "I", "J", "F", "D", OBJ};
    List<Place> places = new ArrayList<>();
    for (String t : ts) {
      ClassDesc td = ClassDesc.ofDescriptor(t);
      places.add(new Place("a static field", t, new ClassDesc[] {}, null, e -> { }));
      places.add(new Place("a field", t, new ClassDesc[] {CD_Object}, null, null));
      places.add(new Place("an array", t, new ClassDesc[] {td.arrayType(), CD_int}, null, null));
    }
    for (String t : new String[] {"C", "S", "I", "J", "F", "D"}) for (int at : new int[] {0, 1, 4, 8, 60}) { places.add(new Place("bytes as they lie from " + at, t, null, null, null)); if (at < 9) places.add(new Place("a direct buffer from " + at, t, null, null, null)); }
    for (Place p : places) for (VarHandle.AccessMode mode : VarHandle.AccessMode.values()) {
      String t = p.type, m = mode.methodName(); ClassDesc td = ClassDesc.ofDescriptor(t); String l = Ops.loadable(t); TypeKind k = Ops.kind(l.charAt(0));
      boolean bytes = p.what.startsWith("bytes"), buffer = p.what.startsWith("a direct");
      boolean view = bytes || buffer; int from = view ? Integer.parseInt(p.what.replaceAll(".* ", "")) : 0;
      int values = m.startsWith("compareAnd") || m.startsWith("weakCompare") ? 2 : m.startsWith("get") && !m.startsWith("getAnd") ? 0 : 1;
      boolean set = m.startsWith("set"), bool = m.startsWith("compareAndSet") || m.startsWith("weakCompare");
      if (view && !(t.equals("I") || t.equals("J")) && from != 0 && from != 1) continue;
      List<ClassDesc> ps = new ArrayList<>();
      ClassDesc self = g.nextName("var"), bb = ClassDesc.of("java.nio.ByteBuffer");
      if (p.what.equals("a field")) ps.add(self); if (p.what.equals("an array")) { ps.add(td.arrayType()); ps.add(CD_int); } if (view) { ps.add(bytes ? CD_byte.arrayType() : bb); ps.add(CD_int); }
      int coords = ps.size();
      for (int i = 0; i < values; i++) ps.add(td);
      MethodTypeDesc mt = MethodTypeDesc.of(set ? CD_void : bool ? CD_boolean : td, ps);
      Object[] v = Ops.values(t); if (t.equals(OBJ)) v = new Object[] {"x", null};
      Object[] some = v.length > 6 ? new Object[] {v[0], v[1], v[2], v[v.length - 1], v[v.length / 2]} : v;
      g.add("var", m + " of " + p.what + ", " + t, "(" + l + l + ")J", e -> {
        CodeBuilder c = e.c; int one = 0, two = k.slotSize(), acc = 2 * two, place = acc + 2, handle = acc + 3; e.sum(acc);
        // The place, holding the first value.
        ClassDesc vh = CD_VarHandle;
        if (coords == 0) { get(c, one, k, t); c.putstatic(self, "sf", td); }
        else if (coords == 1) { make(c, self).dup().astore(place); get(c, one, k, t); c.putfield(self, "f", td); }
        else if (!view) { c.iconst_3(); if (td.isPrimitive()) c.newarray(TypeKind.from(td)); else c.anewarray(td); c.dup().astore(place).iconst_1(); get(c, one, k, t); c.with(ArrayStoreInstruction.of(Opcode.valueOf(Ops.load(t.length() > 1 ? Ops.STR : t) + "ASTORE"))); }
        else { c.bipush(64); if (bytes) c.newarray(TypeKind.BYTE); else c.invokestatic(bb, "allocateDirect", MethodTypeDesc.of(bb, CD_int)); c.astore(place); }
        c.invokestatic(self, "handle", MethodTypeDesc.of(vh)).astore(handle);
        if (view) { coordinates(c, place, coords, p.what, self, from); get(c, one, k, t); insert(c, handle, mt0(ps, coords, td), "set", k, place + 3); }
        coordinates(c, place, coords, p.what, self, from);
        for (int i = 0; i < values; i++) get(c, i == 0 && values == 2 ? one : two, k, t);
        insert(c, handle, mt, m, k, place + 3);
        if (!set) e.eat(bool ? I : k);
        if (coords == 0) c.getstatic(self, "sf", td); else if (coords == 1) c.aload(place).checkcast(self).getfield(self, "f", td);
        else if (!view) c.aload(place).checkcast(td.arrayType()).iconst_1().with(ArrayLoadInstruction.of(Opcode.valueOf(Ops.load(t.length() > 1 ? Ops.STR : t) + "ALOAD")));
        else { coordinates(c, place, coords, p.what, self, from); insert(c, handle, MethodTypeDesc.of(td, ps.subList(0, coords)), "get", k, place + 3); }
        e.eat(k); e.retSum();
      }, Gen.pairs(some, some), Gen.Opt.of().locals(30).also(b -> {
        b.withField("sf", td, 9); b.withField("f", td, 1);
        b.withField("vh", CD_VarHandle, 9);
        // Got once: a case is about the access.
        b.withMethodBody("handle", MethodTypeDesc.of(CD_VarHandle), 9, c -> c.getstatic(self, "vh", CD_VarHandle).areturn());
        b.withMethodBody("<clinit>", MTD_void, 8, c -> {
          MethodTypeDesc find = MethodTypeDesc.of(CD_VarHandle, CD_Class, CD_String, CD_Class);
          Runnable type = () -> { if (td.isPrimitive()) c.getstatic(box(td), "TYPE", CD_Class); else c.ldc(td); };
          if (coords < 2) { c.invokestatic(CD_MethodHandles, "lookup", MethodTypeDesc.of(CD_Lookup)).ldc(self).ldc(coords == 0 ? "sf" : "f"); type.run(); c.invokevirtual(CD_Lookup, coords == 0 ? "findStaticVarHandle" : "findVarHandle", find); }
          else if (!view) c.ldc(td.arrayType()).invokestatic(CD_MethodHandles, "arrayElementVarHandle", MethodTypeDesc.of(CD_VarHandle, CD_Class));
          else c.ldc(td.arrayType()).getstatic(ClassDesc.of("java.nio.ByteOrder"), "BIG_ENDIAN", ClassDesc.of("java.nio.ByteOrder")).invokestatic(CD_MethodHandles, bytes ? "byteArrayViewVarHandle" : "byteBufferViewVarHandle", MethodTypeDesc.of(CD_VarHandle, CD_Class, ClassDesc.of("java.nio.ByteOrder")));
          c.putstatic(self, "vh", CD_VarHandle).return_();
        });
      }));
    }
  }
  static MethodTypeDesc mt0(List<ClassDesc> ps, int coords, ClassDesc td) { List<ClassDesc> l = new ArrayList<>(ps.subList(0, coords)); l.add(td); return MethodTypeDesc.of(CD_void, l); }
  static void get(CodeBuilder c, int slot, TypeKind k, String t) { c.loadLocal(k, slot); cut(c, t); }
  static void coordinates(CodeBuilder c, int place, int n, String what, ClassDesc self, int from) {
    if (n == 0) return;
    c.aload(place);
    if (n == 1) c.checkcast(self);
    if (n == 2) c.loadConstant(what.equals("an array") ? 1 : from);
  }
  /** Calls with the handle below what is on the stack already: takes it into locals first. */
  static void insert(CodeBuilder c, int handle, MethodTypeDesc mt, String m, TypeKind k, int at) {
    int s = at; List<int[]> slots = new ArrayList<>();
    for (int i = mt.parameterCount() - 1; i >= 0; i--) { TypeKind p = TypeKind.from(mt.parameterType(i)).asLoadable(); c.storeLocal(p, s); slots.add(new int[] {s, p.ordinal()}); s += p.slotSize(); }
    c.aload(handle);
    for (int i = slots.size() - 1; i >= 0; i--) c.loadLocal(TypeKind.values()[slots.get(i)[1]], slots.get(i)[0]);
    c.invokevirtual(CD_VarHandle, m, mt);
  }

  // ---- invokedynamic ----

  static void dynamic() {
    MethodTypeDesc boot = MethodTypeDesc.ofDescriptor("(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/Object;"), bootCS = MethodTypeDesc.ofDescriptor("(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;)Ljava/lang/invoke/CallSite;");
    ClassDesc constant = ClassDesc.of("java.lang.invoke.ConstantCallSite"), mutable = ClassDesc.of("java.lang.invoke.MutableCallSite"), vol = ClassDesc.of("java.lang.invoke.VolatileCallSite"), ise = ClassDesc.of("java.lang.IllegalStateException");
    Map<String, java.util.function.BiConsumer<CodeBuilder, ClassDesc>> boots = new LinkedHashMap<>();
    MethodHandleDesc[] h = new MethodHandleDesc[1];
    java.util.function.BiFunction<ClassDesc, String, ConstantDesc> target = (s, n) -> MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, s, n, INT_INT);
    for (ClassDesc site : new ClassDesc[] {constant, mutable, vol}) boots.put("a " + site.displayName(), (c, s) -> c.new_(site).dup().ldc(target.apply(s, "a")).invokespecial(site, "<init>", MethodTypeDesc.of(CD_void, CD_MethodHandle)).dup().astore(3).instanceOf(mutable).pop().aload(3).areturn());
    boots.put("one that throws", (c, s) -> c.new_(ise).dup().ldc("no site").invokespecial(ise, "<init>", MethodTypeDesc.of(CD_void, CD_String)).athrow());
    boots.put("one that throws an Error", (c, s) -> c.new_(ClassDesc.of("java.lang.AssertionError")).dup().invokespecial(ClassDesc.of("java.lang.AssertionError"), "<init>", MTD_void).athrow());
    boots.put("one that gives null", (c, s) -> c.aconst_null().areturn());
    boots.put("one that gives no site", (c, s) -> c.ldc("site").areturn());
    boots.put("one that gives a site of another type", (c, s) -> c.new_(constant).dup().ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, s, "other", MethodTypeDesc.of(CD_long, CD_int))).invokespecial(constant, "<init>", MethodTypeDesc.of(CD_void, CD_MethodHandle)).areturn());
    for (var x : boots.entrySet()) {
      ClassDesc self = g.nextName("indy");
      g.add("indy", "invokedynamic, " + x.getKey(), "(I)I", e -> { e.c.iload(0).invokedynamic(DynamicCallSiteDesc.of(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self, "boot", boot), "it", INT_INT)); e.ret(I); }, Gen.each(1, 2, 0, 3), also(self, b -> b.withMethodBody("boot", boot, 9, c -> { c.iconst_1().invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_int)); x.getValue().accept(c, self); })));
    }
    ClassDesc self = g.nextName("indy");
    g.add("indy", "invokedynamic without a method to ask", "(I)I", e -> { e.c.iload(0).invokedynamic(DynamicCallSiteDesc.of(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, self, "none", boot), "it", INT_INT)); e.ret(I); }, Gen.each(1, 2));
    // A site whose target changes while the code that calls it is compiled.
    for (ClassDesc site : new ClassDesc[] {mutable, vol}) { ClassDesc me = g.nextName("indy");
      g.add("indy", "a " + site.displayName() + " that is given another target each 300 rounds", "(I)J", e -> {
        CodeBuilder c = e.c; e.sum(1); Label head = c.newLabel(), out = c.newLabel(), same = c.newLabel(), b = c.newLabel(), set = c.newLabel();
        c.iconst_0().istore(3).labelBinding(head).iload(3).loadConstant(1500).if_icmpge(out).iload(3).iload(0).iadd().invokedynamic(DynamicCallSiteDesc.of(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, me, "boot", boot), "it", INT_INT)); e.eat(I);
        c.iload(3).loadConstant(300).irem().loadConstant(299).if_icmpne(same).getstatic(me, "site", ClassDesc.of("java.lang.invoke.CallSite")).iload(3).loadConstant(600).irem().loadConstant(300).if_icmplt(b).ldc(target.apply(me, "a")).goto_(set).labelBinding(b).ldc(target.apply(me, "c")).labelBinding(set).invokevirtual(ClassDesc.of("java.lang.invoke.CallSite"), "setTarget", MethodTypeDesc.of(CD_void, CD_MethodHandle));
        c.labelBinding(same).iinc(3, 1).goto_(head).labelBinding(out); e.retSum();
      }, Gen.each(1, 7), also(me, b -> { b.withField("site", ClassDesc.of("java.lang.invoke.CallSite"), 9); b.withMethodBody("boot", boot, 9, c -> c.new_(site).dup().ldc(target.apply(me, "a")).invokespecial(site, "<init>", MethodTypeDesc.of(CD_void, CD_MethodHandle)).dup().putstatic(me, "site", ClassDesc.of("java.lang.invoke.CallSite")).areturn()); }).locals(3)); }
    // Arguments of each type, with a constant for the method that makes the site.
    for (String t : new String[] {"Z", "B", "C", "S", "I", "J", "F", "D", Ops.STR}) { ClassDesc me = g.nextName("indy"); ClassDesc td = ClassDesc.ofDescriptor(t); String l = Ops.loadable(t); TypeKind k = Ops.kind(l.charAt(0)); MethodTypeDesc mt = MethodTypeDesc.of(td, td);
      g.add("indy", "invokedynamic with a " + t, "(" + l + ")" + (l.length() > 1 ? OBJ : l), e -> { get(e.c, 0, k, t); e.c.invokedynamic(DynamicCallSiteDesc.of(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, me, "boot", MethodTypeDesc.ofDescriptor("(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;")), "it", mt, MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, me, "id", mt))); e.ret(k); }, Gen.each(Ops.values(t)), Gen.Opt.of().also(b -> {
        b.withMethodBody("id", mt, 9, c -> c.loadLocal(k, 0).return_(k));
        b.withMethodBody("boot", MethodTypeDesc.ofDescriptor("(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;"), 9, c -> c.new_(constant).dup().aload(3).invokespecial(constant, "<init>", MethodTypeDesc.of(CD_void, CD_MethodHandle)).areturn());
      })); }
    // As javac uses it: text put together, and a lambda.
    DirectMethodHandleDesc concat = ConstantDescs.ofCallsiteBootstrap(ClassDesc.of("java.lang.invoke.StringConcatFactory"), "makeConcatWithConstants", ClassDesc.of("java.lang.invoke.CallSite"), CD_String, CD_Object.arrayType());
    g.add("indy", "text put together", "(IJFD" + OBJ + ")" + OBJ, e -> { e.c.iload(0).lload(1).fload(3).dload(4).aload(6).invokedynamic(DynamicCallSiteDesc.of(concat, "makeConcatWithConstants", MethodTypeDesc.ofDescriptor("(IJFD" + OBJ + ")Ljava/lang/String;"), "a\1b\1c\1d\1e\1f\2", "const")); e.ret(A); }, List.of(new Object[] {1, 2L, 3f, 4d, "x"}, new Object[] {-1, Long.MIN_VALUE, Float.NaN, -0d, null}));
    DirectMethodHandleDesc meta = ConstantDescs.ofCallsiteBootstrap(ClassDesc.of("java.lang.invoke.LambdaMetafactory"), "metafactory", ClassDesc.of("java.lang.invoke.CallSite"), CD_MethodType, CD_MethodHandle, CD_MethodType);
    ClassDesc me = g.nextName("indy"), op = ClassDesc.of("java.util.function.IntUnaryOperator");
    g.add("indy", "a lambda that holds a value", "(I)I", e -> { e.c.iload(0).invokedynamic(DynamicCallSiteDesc.of(meta, "applyAsInt", MethodTypeDesc.of(op, CD_int), INT_INT, MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, me, "two", MethodTypeDesc.of(CD_int, CD_int, CD_int)), INT_INT)).bipush(12).invokeinterface(op, "applyAsInt", INT_INT); e.ret(I); }, Gen.each(1, 5, 0), Gen.Opt.of().also(b -> b.withMethodBody("two", MethodTypeDesc.of(CD_int, CD_int, CD_int), 9, c -> c.iload(1).iload(0).idiv().ireturn())));
  }
  /** The stack runs over at each kind of call, with objects among the arguments: the error is made while they lie there. */
  static void overflow() {
    MethodTypeDesc mt = MethodTypeDesc.ofDescriptor("(" + OBJ + "IJ" + OBJ + ")I"), boot = MethodTypeDesc.ofDescriptor("(Ljava/lang/invoke/MethodHandles$Lookup;Ljava/lang/String;Ljava/lang/invoke/MethodType;Ljava/lang/invoke/MethodHandle;)Ljava/lang/invoke/CallSite;");
    for (String how : new String[] {"invokestatic", "invokevirtual", "invokeinterface", "invokespecial", "synchronized", "invokedynamic", "a static handle", "a virtual handle", "an interface's handle", "a handle of another type", "native code"}) {
      ClassDesc self = g.nextName("over"), itf = sub(self, "T"), o = sub(self, "O"), constant = ClassDesc.of("java.lang.invoke.ConstantCallSite");
      boolean stat = how.equals("invokestatic") || how.equals("invokedynamic") || how.equals("a static handle") || how.equals("native code");
      int at = stat ? 0 : 1;
      byte[] face = Gen.cls(itf, CD_Object, 0x601, b -> { if (!stat) b.withMethod("down", mt, 0x401, m -> { }); });
      byte[] cls = Gen.cls(o, CD_Object, 0x21, b -> { b.withInterfaceSymbols(itf); Gen.init(b, CD_Object); b.withField("n", CD_int, 9); b.withField("vh", CD_VarHandle, 9);
        if (how.equals("invokedynamic")) b.withMethodBody("boot", boot, 9, c -> c.new_(constant).dup().aload(3).invokespecial(constant, "<init>", MethodTypeDesc.of(CD_void, CD_MethodHandle)).areturn());
        b.withMethodBody("down", mt, 1 | (stat ? 8 : 0) | (how.equals("synchronized") ? 0x20 : 0) | (how.equals("invokespecial") ? 0x10 : 0), c -> {
          Label go = c.newLabel();
          c.iload(at + 1).ifge(go).iconst_0().ireturn().labelBinding(go).bipush(7);
          MethodTypeDesc with = mt.insertParameterTypes(0, how.startsWith("an interface") ? itf : how.startsWith("a handle") ? CD_Object : o);
          if (how.equals("a static handle")) c.ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, o, "down", mt));
          if (how.equals("a virtual handle") || how.startsWith("a handle")) c.ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.VIRTUAL, o, "down", mt));
          if (how.startsWith("an interface")) c.ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.INTERFACE_VIRTUAL, itf, "down", mt));
          if (!stat) c.aload(0);
          c.aload(at + 4).iload(at + 1).iconst_1().iadd().lload(at + 2).aload(at);  // the objects change places
          switch (how) { case "invokestatic", "native code" -> c.invokestatic(o, "down", mt); case "invokevirtual", "synchronized" -> c.invokevirtual(o, "down", mt); case "invokeinterface" -> c.invokeinterface(itf, "down", mt); case "invokespecial" -> c.invokespecial(o, "down", mt);
            case "invokedynamic" -> c.invokedynamic(DynamicCallSiteDesc.of(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, o, "boot", boot), "it", mt, MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, o, "down", mt)));
            case "a static handle" -> c.invokevirtual(CD_MethodHandle, "invokeExact", mt); default -> c.invokevirtual(CD_MethodHandle, how.startsWith("a handle") ? "invoke" : "invokeExact", with); }
          if (how.equals("native code")) { c.aload(at).iconst_0().aload(at).iconst_0().iconst_0().invokestatic(ClassDesc.of("java.lang.System"), "arraycopy", MethodTypeDesc.ofDescriptor("(" + OBJ + "I" + OBJ + "II)V")); }
          c.iadd().ireturn();
        }); });
      g.add("over", "a stack that runs over at " + how, "(I)J", e -> {
        CodeBuilder c = e.c; e.sum(1); Label head = c.newLabel(), out = c.newLabel(), from = c.newLabel(), to = c.newLabel(), h = c.newLabel();
        c.iconst_0().istore(3).labelBinding(head).iload(3).iconst_3().if_icmpge(out).iinc(3, 1).labelBinding(from);
        if (!stat) make(c, o);
        c.iload(0).newarray(TypeKind.INT).iconst_0().loadConstant(5L).ldc("last");
        if (stat) c.invokestatic(o, "down", mt); else c.invokevirtual(o, "down", mt);
        e.eat(I); c.labelBinding(to).goto_(head).labelBinding(h).invokevirtual(CD_Object, "getClass", MethodTypeDesc.of(CD_Class)).invokevirtual(CD_Class, "getName", MethodTypeDesc.of(CD_String)); e.eat(A); c.goto_(head).labelBinding(out); e.retSum();
        c.exceptionCatchAll(from, to, h);
      }, Gen.each(9), Gen.Opt.of().locals(3).no("L").with("T", face).with("O", cls));
    }
  }
  static Gen.Opt also(ClassDesc self, java.util.function.Consumer<ClassBuilder> more) {
    return Gen.Opt.of().also(more).also(b -> { b.withMethodBody("a", INT_INT, 9, c -> c.iload(0).bipush(100).iadd().ireturn()); b.withMethodBody("c", INT_INT, 9, c -> c.iload(0).bipush(7).imul().ireturn()); b.withMethodBody("other", MethodTypeDesc.of(CD_long, CD_int), 9, c -> c.lconst_1().lreturn()); });
  }
}
