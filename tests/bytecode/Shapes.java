import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;
import java.util.function.*;

import static java.lang.constant.ConstantDescs.*;

/** The shapes of code: switches, loops no compiler writes, subroutines, handlers, an exception at each instruction that can throw one, and sizes. */
final class Shapes {
  static final TypeKind I = Gen.I, J = Gen.J, F = Gen.F, D = Gen.D, A = Gen.A;
  static final String OBJ = Ops.OBJ;
  static Gen g;
  static void all(Gen gen) { g = gen; switches(); loops(); subroutines(); handlers(); throwing(); sizes(); }

  // ---- switches ----

  static void aSwitch(String what, boolean table, int low, int[] keys, Integer sameAsDefault, boolean backward) {
    int many = keys.length;
    List<Object[]> v = new ArrayList<>();
    TreeSet<Integer> values = new TreeSet<>(List.of(0, 1, -1, Integer.MIN_VALUE, Integer.MAX_VALUE, 12345));
    for (int i = 0; i < many; i += Math.max(1, many / 12)) { values.add(keys[i]); values.add(keys[i] + 1); values.add(keys[i] - 1); }
    if (many > 0) { values.add(keys[many - 1]); values.add(keys[many - 1] + 1); }
    for (int x : values) v.add(new Object[] {x});
    boolean big = many > 200;
    g.add("switch", what + (backward ? ", jumping back" : ""), "(I)I", e -> {
      CodeBuilder c = e.c; int n = e.params;
      Label otherwise = c.newLabel(), head = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(n);
      c.labelBinding(head);
      if (backward) { c.iinc(n, 1).iload(n).bipush(9).if_icmpge(out).iinc(0, 1); }
      Label[] l = new Label[Math.min(many, 60)]; for (int i = 0; i < l.length; i++) l[i] = c.newLabel();
      List<SwitchCase> cases = new ArrayList<>();
      for (int i = 0; i < many; i++) cases.add(SwitchCase.of(keys[i], sameAsDefault != null && i % sameAsDefault == 0 ? otherwise : backward && i % 3 == 0 ? head : l[i % l.length]));
      c.bipush(55).iload(0);  // a value below, which each case finds
      if (backward) c.swap().pop();
      if (table) c.tableswitch(low, low + many - 1, otherwise, cases); else c.lookupswitch(otherwise, cases);
      for (int i = 0; i < l.length; i++) { c.labelBinding(l[i]); if (!backward) c.loadConstant(1000 + i).iadd(); else c.loadConstant(1000 + i); if (i % 4 == 3 && i + 1 < l.length && !backward) continue; c.iload(n).iadd(); e.ret(I); }
      c.labelBinding(otherwise); if (backward) c.bipush(-5).iload(n).iadd(); else c.bipush(-5).iadd(); e.ret(I);
      c.labelBinding(out).iload(0); e.ret(I);
    }, v, big ? Gen.Opt.of().big().locals(1) : (table && low + many - 1 == Integer.MAX_VALUE ? Gen.Opt.of().no("N") : Gen.Opt.of()).locals(1));
  }
  static int[] range(int low, int n) { int[] k = new int[n]; for (int i = 0; i < n; i++) k[i] = low + i; return k; }
  static void switches() {
    for (boolean back : new boolean[] {false, true}) {
      int[][] tables = {{0, 1}, {5, 1}, {Integer.MIN_VALUE, 1}, {Integer.MIN_VALUE, 3}, {Integer.MIN_VALUE, 40}, {Integer.MAX_VALUE, 1}, {Integer.MAX_VALUE - 2, 3}, {Integer.MAX_VALUE - 39, 40}, {-3, 7}, {0, 4}, {0, 5}, {-1, 2}, {100, 300}, {0, 1900}, {-900, 1400}};
      for (int[] t : tables) for (Integer same : new Integer[] {null, 2}) aSwitch("tableswitch from " + t[0] + ", " + t[1] + " cases" + (same == null ? "" : ", each second the default"), true, t[0], range(t[0], t[1]), same, back);
      Random r = new Random(5);
      for (int n : new int[] {0, 1, 2, 3, 4, 5, 6, 9, 17, 100, 700, 2000}) for (int how = 0; how < 4; how++) {
        TreeSet<Integer> k = new TreeSet<>();
        while (k.size() < n) k.add(switch (how) { case 0 -> r.nextInt(); case 1 -> k.size() * 2 - n; case 2 -> (k.size() / 7) * 1000 + k.size() % 7; default -> k.isEmpty() ? Integer.MIN_VALUE : k.size() == 1 ? Integer.MAX_VALUE : k.size() - 5; });
        aSwitch("lookupswitch of " + n + " cases, " + new String[] {"anywhere", "each second number", "in groups", "from the smallest to the largest"}[how], false, 0, k.stream().mapToInt(x -> x).toArray(), n % 2 == 0 ? null : 3, back);
      }
    }
  }

  // ---- loops ----

  static void loops() {
    List<Object[]> v = List.of(new Object[] {0, 5}, new Object[] {1, 5}, new Object[] {0, 200}, new Object[] {1, 201}, new Object[] {1, 0});
    g.add("loop", "a loop entered at two places", "(II)I", e -> {
      CodeBuilder c = e.c; Label a = c.newLabel(), b = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(2).iload(0).ifne(b).labelBinding(a).iinc(2, 3).labelBinding(b).iinc(2, 5).iinc(1, -1).iload(1).ifgt(a).labelBinding(out).iload(2); e.ret(I);
    }, v, Gen.Opt.of().locals(1));
    g.add("loop", "two loops into each other's middle", "(II)I", e -> {
      CodeBuilder c = e.c; Label a = c.newLabel(), b = c.newLabel(), x = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(2).iload(0).ifne(b).labelBinding(a).iinc(2, 1).iinc(1, -1).iload(1).ifle(out).iload(2).iconst_3().irem().ifeq(b).goto_(a).labelBinding(b).iinc(2, 7).iinc(1, -1).iload(1).ifle(out).iload(2).iconst_2().irem().ifeq(a).goto_(b).labelBinding(out).iload(2); e.ret(I);
    }, v, Gen.Opt.of().locals(1));
    for (int depth : new int[] {2, 3, 6, 12}) g.add("loop", depth + " loops with one head", "(II)I", e -> {
      CodeBuilder c = e.c; Label head = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(2).labelBinding(head).iinc(1, -1).iload(1).iflt(out);
      for (int i = 0; i < depth; i++) { c.iinc(2, i + 1).iload(1).loadConstant(i + 2).irem().ifeq(head); }
      c.goto_(head).labelBinding(out).iload(2); e.ret(I);
    }, v, Gen.Opt.of().locals(1));
    for (int depth : new int[] {2, 4, 8, 20}) g.add("loop", depth + " loops within one another", "(II)I", e -> {
      CodeBuilder c = e.c; int count = 2, l = 3; Label[] head = new Label[depth], out = new Label[depth];
      c.iconst_0().istore(count);
      for (int i = 0; i < depth; i++) { head[i] = c.newLabel(); out[i] = c.newLabel(); c.iconst_0().istore(l + i).labelBinding(head[i]).iload(l + i).loadConstant(depth > 8 ? (i % 5 == 0 ? 2 : 1) : 2).if_icmpge(out[i]); }
      c.iinc(count, 1).iload(count).iload(1).iadd().istore(1);
      for (int i = depth - 1; i >= 0; i--) c.iinc(l + i, 1).goto_(head[i]).labelBinding(out[i]);
      c.iload(count).iload(1).ixor(); e.ret(I);
    }, v, Gen.Opt.of().locals(depth + 1));
    g.add("loop", "leaving three loops at once, and going on with the middle one", "(II)I", e -> {
      CodeBuilder c = e.c; Label a = c.newLabel(), b = c.newLabel(), d = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(2).labelBinding(a).iconst_0().istore(3).labelBinding(b).iinc(3, 1).iconst_0().istore(4).labelBinding(d).iinc(4, 1).iinc(2, 1).iinc(1, -1).iload(1).iflt(out).iload(4).iconst_3().if_icmplt(d).iload(3).iconst_4().if_icmplt(b).goto_(a).labelBinding(out).iload(2).bipush(100).imul().iload(3).bipush(10).imul().iadd().iload(4).iadd(); e.ret(I);
    }, v, Gen.Opt.of().locals(3));
    // A jump back with values on the stack.
    for (String ts : new String[] {"I", "J", "F", "D", "A", "IJFDA", "AAA", "DJ", "IIIIIIIIII"}) for (int call = 0; call < 3; call++) {
      int how = call;
      g.add("loop", "a jump back with " + ts + " on the stack" + new String[] {"", ", a call each round", ", an object made each round"}[call], "(II)J", e -> {
        CodeBuilder c = e.c; e.sum(2); Label head = c.newLabel(), out = c.newLabel();
        for (int i = 0; i < ts.length(); i++) e.push(i % 2 == 0 && ts.charAt(i) == 'A' ? null : Ops.value(ts.charAt(i), i));
        c.labelBinding(head).iinc(1, -1).iload(1).iflt(out);
        if (how == 1) { c.iload(1); e.far(); e.eat(I); }
        char top = ts.charAt(ts.length() - 1);
        switch (top) { case 'I' -> c.iload(1).iadd(); case 'J' -> c.iload(1).i2l().ladd(); case 'F' -> c.fconst_1().fadd(); case 'D' -> c.dconst_1().dadd();
          default -> { if (how == 2) c.pop().iload(1).loadConstant(1000).iadd().invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int)); else { c.pop(); c.ldc("t"); } } }
        if (how == 2) c.iconst_3().newarray(TypeKind.INT).pop();
        c.goto_(head).labelBinding(out);
        for (int i = ts.length() - 1; i >= 0; i--) e.eat(Ops.kind(ts.charAt(i)));
        e.retSum();
      }, v, Gen.Opt.of().locals(2));
    }
    for (int version : new int[] {49, ClassFile.JAVA_24_VERSION}) {
      g.add("loop", "code after a loop without end, version " + version, "(II)I", e -> {
        CodeBuilder c = e.c; Label head = c.newLabel();
        c.iconst_0().istore(2).labelBinding(head).iinc(2, 1).iinc(1, -1).iconst_5().iload(1).idiv().pop().goto_(head); c.iload(2); e.ret(I);
      }, v.subList(0, 4), Gen.Opt.of().locals(1).version(version));
      g.add("loop", "a loop without end that a call's exception leaves, version " + version, "(II)I", e -> {
        CodeBuilder c = e.c; Label head = c.newLabel();
        c.labelBinding(head).iload(1).iconst_m1().iadd().dup().istore(1); e.call(ClassDesc.of("java.lang.Integer"), "toString", "(I)Ljava/lang/String;"); c.iload(1).iconst_1().isub().invokevirtual(CD_String, "charAt", MethodTypeDesc.of(CD_char, CD_int)).pop().goto_(head);
      }, v, Gen.Opt.of().version(version));
    }
    g.add("loop", "a branch to itself", "(II)I", e -> { CodeBuilder c = e.c; Label a = c.newLabel(); c.labelBinding(a).iinc(1, -1).iload(1).ifgt(a).iload(1); e.ret(I); }, v);
    g.add("loop", "a loop at the first instruction", "(II)I", e -> { e.noLoop(); CodeBuilder c = e.c; Label a = c.newLabel(); Label more = c.newLabel(); c.labelBinding(a).iload(1).ifgt(more).iload(1); e.ret(I); c.labelBinding(more).iinc(1, -1).goto_(a); }, v);
    g.add("loop", "goto_w back and forth", "(II)I", e -> { CodeBuilder c = e.c; Label a = c.newLabel(), b = c.newLabel(), out = c.newLabel(); c.goto_w(b).labelBinding(a).iinc(0, 3).labelBinding(b).iinc(1, -1).iload(1).ifle(out).goto_w(a).labelBinding(out).iload(0); e.ret(I); }, v);
  }

  // ---- subroutines: jsr, ret ----

  static CodeBuilder jsr(CodeBuilder c, Label l, boolean wide) { return c.with(DiscontinuedInstruction.JsrInstruction.of(wide ? Opcode.JSR_W : Opcode.JSR, l)); }
  static CodeBuilder ret(CodeBuilder c, int slot) { return c.with(DiscontinuedInstruction.RetInstruction.of(slot > 255 ? Opcode.RET_W : Opcode.RET, slot)); }
  static void subroutines() {
    List<Object[]> v = List.of(new Object[] {0, 5}, new Object[] {1, 5}, new Object[] {7, 200}, new Object[] {-1, 0});
    for (int version : new int[] {45, 48, 49}) for (boolean wide : new boolean[] {false, true}) for (int slot : new int[] {3, 300}) {
      String how = (wide ? "jsr_w" : "jsr") + (slot > 255 ? ", wide ret" : "") + ", version " + version;
      Supplier<Gen.Opt> o = () -> Gen.Opt.of().version(version).locals(slot + 6);
      g.add("jsr", "called from two places, " + how, "(II)I", e -> {
        CodeBuilder c = e.c; Label sub = c.newLabel(); e.noLoop();
        c.iload(0).istore(2); jsr(c, sub, wide); c.iinc(2, 10); jsr(c, sub, wide); c.iload(2); e.ret(I);
        c.labelBinding(sub).astore(slot).iload(2).iconst_3().imul().istore(2); ret(c, slot);
      }, v, o.get());
      g.add("jsr", "in a loop, with a loop in it, " + how, "(II)I", e -> {
        CodeBuilder c = e.c; Label sub = c.newLabel(), head = c.newLabel(), out = c.newLabel(), h2 = c.newLabel(), o2 = c.newLabel(); e.noLoop();
        c.iconst_0().istore(2).labelBinding(head).iinc(1, -1).iload(1).iflt(out); jsr(c, sub, wide); c.goto_(head).labelBinding(out).iload(2); e.ret(I);
        c.labelBinding(sub).astore(slot).iconst_0().istore(slot + 1).labelBinding(h2).iload(slot + 1).bipush(20).if_icmpge(o2).iinc(2, 3).iinc(slot + 1, 1).goto_(h2).labelBinding(o2); ret(c, slot);
      }, v, o.get());
      g.add("jsr", "one within another, " + how, "(II)I", e -> {
        CodeBuilder c = e.c; Label a = c.newLabel(), b = c.newLabel(); e.noLoop();
        c.iload(1).istore(2); jsr(c, a, wide); jsr(c, a, wide); c.iload(2); e.ret(I);
        c.labelBinding(a).astore(slot).iinc(2, 1); jsr(c, b, wide); c.iinc(2, 100); ret(c, slot);
        c.labelBinding(b).astore(slot + 1).iload(2).iload(0).ixor().istore(2); ret(c, slot + 1);
      }, v, o.get());
      g.add("jsr", "as finally was written, with an exception, " + how, "(II)I", e -> {
        CodeBuilder c = e.c; Label sub = c.newLabel(), from = c.newLabel(), to = c.newLabel(), h = c.newLabel(); e.noLoop();
        c.labelBinding(from).iload(1).iload(0).idiv().istore(2).labelBinding(to); jsr(c, sub, wide); c.iload(2); e.ret(I);
        c.labelBinding(h).astore(slot + 2); jsr(c, sub, wide); c.aload(slot + 2).athrow();
        c.labelBinding(sub).astore(slot).iload(1).invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_int)); ret(c, slot);
        c.exceptionCatchAll(from, to, h);
      }, v, o.get());
      g.add("jsr", "a subroutine that is left with goto, and values below, " + how, "(II)I", e -> {
        CodeBuilder c = e.c; Label sub = c.newLabel(), away = c.newLabel(), back = c.newLabel(); e.noLoop();
        c.iload(1).istore(2).bipush(50); jsr(c, sub, wide); c.iadd(); e.ret(I);
        c.labelBinding(sub).astore(slot).iload(2).iload(0).ifgt(away); ret(c, slot);
        c.labelBinding(away).isub(); e.ret(I);
      }, v, o.get());
    }
  }

  // ---- handlers ----

  static void handlers() {
    List<Object[]> v = List.of(new Object[] {0, 5}, new Object[] {1, 5}, new Object[] {3, 0}, new Object[] {0, 60});
    MethodTypeDesc log = MethodTypeDesc.of(CD_void, CD_Object);
    g.add("handler", "that covers itself", "(II)I", e -> {
      CodeBuilder c = e.c; Label from = c.newLabel(), to = c.newLabel(), h = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(2).labelBinding(from).iinc(2, 1).bipush(30).iload(0).idiv().istore(3).iload(3); e.ret(I);
      c.labelBinding(h).pop().iinc(2, 1).iload(2).iload(1).if_icmpge(out).bipush(7).iload(0).idiv().pop().iload(2); e.ret(I); c.labelBinding(to).labelBinding(out).iload(2).ineg(); e.ret(I);
      c.exceptionCatchAll(from, to, h);
    }, v, Gen.Opt.of().locals(2));
    g.add("handler", "that is the range itself, entered with null first", "(II)I", e -> {
      CodeBuilder c = e.c; Label h = c.newLabel(), to = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(2).aconst_null().labelBinding(h).invokestatic(Gen.S, "log", log).iinc(2, 1).iload(2).iload(1).if_icmpgt(out).bipush(7).iload(0).idiv().istore(2).labelBinding(to).labelBinding(out).iload(2); e.ret(I);
      c.exceptionCatchAll(h, to, h);
    }, v, Gen.Opt.of().locals(1));
    g.add("handler", "that begins inside its range and is fallen into", "(II)I", e -> {
      CodeBuilder c = e.c; Label from = c.newLabel(), h = c.newLabel(), to = c.newLabel(), out = c.newLabel();
      c.iconst_0().istore(2).labelBinding(from).iload(1).iload(0).idiv().istore(2).new_(CD_Exception).dup().invokespecial(CD_Exception, "<init>", MTD_void)
        .labelBinding(h).invokestatic(Gen.S, "log", log).iinc(2, 1).iload(2).bipush(90).if_icmpgt(out).iload(2).iload(1).if_icmpge(out).iload(1).iload(0).idiv().pop().labelBinding(to).labelBinding(out).iload(2); e.ret(I);
      c.exceptionCatchAll(from, to, h);
    }, v, Gen.Opt.of().locals(1));
    g.add("handler", "first of several that fits, by class", "(II)I", e -> {
      CodeBuilder c = e.c; Label from = c.newLabel(), to = c.newLabel(), h1 = c.newLabel(), h2 = c.newLabel(), h3 = c.newLabel(), x = c.newLabel();
      c.labelBinding(from).iload(0).iconst_1().if_icmpne(x).aconst_null().athrow().labelBinding(x).iload(1).iload(0).idiv().istore(2).labelBinding(to).iload(2); e.ret(I);
      c.labelBinding(h1).pop().iconst_1(); e.ret(I); c.labelBinding(h2).pop().iconst_2(); e.ret(I); c.labelBinding(h3).pop().iconst_3(); e.ret(I);
      c.exceptionCatch(from, to, h1, ClassDesc.of("java.lang.IllegalStateException")).exceptionCatch(from, to, h2, ClassDesc.of("java.lang.ArithmeticException")).exceptionCatch(from, to, h3, ClassDesc.of("java.lang.RuntimeException")).exceptionCatchAll(from, to, h1);
    }, v, Gen.Opt.of().locals(1));
    g.add("handler", "whose class is not there", "(II)I", e -> {
      CodeBuilder c = e.c; Label from = c.newLabel(), to = c.newLabel(), h = c.newLabel();
      c.labelBinding(from).iload(1).iload(0).idiv().istore(2).labelBinding(to).iload(2); e.ret(I);
      c.labelBinding(h).pop().iconst_1(); e.ret(I); c.exceptionCatch(from, to, h, ClassDesc.of("b.Nowhere"));
    }, v, Gen.Opt.of().locals(1).version(49));
    g.add("handler", "three deep, each throwing again", "(II)I", e -> {
      CodeBuilder c = e.c; Label f = c.newLabel(), t = c.newLabel(), h1 = c.newLabel(), t1 = c.newLabel(), h2 = c.newLabel(), t2 = c.newLabel(), h3 = c.newLabel();
      c.iconst_0().istore(2).labelBinding(f).iload(1).iload(0).idiv(); e.ret(I); c.labelBinding(t);
      c.labelBinding(h1).iinc(2, 1).athrow().labelBinding(t1).labelBinding(h2).iinc(2, 10).pop().aconst_null().athrow().labelBinding(t2).labelBinding(h3).invokestatic(Gen.S, "log", log).iload(2); e.ret(I);
      c.exceptionCatchAll(f, t, h1).exceptionCatchAll(h1, t1, h2).exceptionCatchAll(h2, t2, h3);
    }, v, Gen.Opt.of().locals(1));
    g.add("handler", "a loop whose rounds throw", "(II)J", e -> {
      CodeBuilder c = e.c; e.sum(2); Label head = c.newLabel(), out = c.newLabel(), f = c.newLabel(), t = c.newLabel(), h = c.newLabel();
      c.labelBinding(head).iinc(1, -1).iload(1).iflt(out).labelBinding(f).bipush(100).iload(1).iconst_3().irem().idiv(); e.eat(I); c.labelBinding(t).goto_(head).labelBinding(h); e.eat(A); c.iload(1); e.eat(I); c.goto_(head).labelBinding(out); e.retSum();
      c.exceptionCatchAll(f, t, h);
    }, v, Gen.Opt.of().locals(2));
    g.add("handler", "athrow of null, of an argument, of a constant null", "(" + OBJ + ")I", e -> { e.c.aload(0).checkcast(CD_Throwable).athrow(); }, Gen.each(null, "x", (Gen.Make) e -> e.c.new_(CD_Exception).dup().ldc("mine").invokespecial(CD_Exception, "<init>", MethodTypeDesc.of(CD_void, CD_String))));
  }
  static final ClassDesc CD_Exception = ClassDesc.of("java.lang.Exception");

  // ---- an exception at each instruction that can throw one, with values in locals and on the stack ----

  record Throwing(String what, Gen.Body body) {}
  static void throwing() {
    ClassDesc point = ClassDesc.of("java.awt.Point"), list = CD_List, nowhere = ClassDesc.of("b.Nowhere"), ints = CD_int.arrayType();
    MethodTypeDesc none = MethodTypeDesc.of(CD_int);
    List<Throwing> t = new ArrayList<>();
    // Local 0 is null; each leaves nothing on the stack.
    for (String k : new String[] {"I", "J", "F", "D", "B", "C", "S", "[I", "Z"}) {
      ClassDesc at = ClassDesc.ofDescriptor("[" + k); String l = Ops.load(k); TypeKind kd = Ops.kind(Ops.loadable(k).charAt(0));
      Gen.Body drop = e -> e.c.with(StackInstruction.of(kd.slotSize() == 2 ? Opcode.POP2 : Opcode.POP));
      t.add(new Throwing(l + "ALOAD of null " + k, e -> { e.c.aload(0).checkcast(at).iconst_1().with(ArrayLoadInstruction.of(Opcode.valueOf(l + "ALOAD"))); drop.emit(e); }));
      t.add(new Throwing(l + "ALOAD out of bounds " + k, e -> { e.c.iconst_2(); if (k.length() == 1) e.c.newarray(TypeKind.fromDescriptor(k)); else e.c.anewarray(ints); e.c.iconst_2().with(ArrayLoadInstruction.of(Opcode.valueOf(l + "ALOAD"))); drop.emit(e); }));
      t.add(new Throwing(l + "ASTORE into null " + k, e -> { e.c.aload(0).checkcast(at).iconst_1(); if (k.equals("[I")) e.c.aconst_null(); else zero(e, kd); e.c.with(ArrayStoreInstruction.of(Opcode.valueOf(l + "ASTORE"))); }));
      t.add(new Throwing(l + "ASTORE out of bounds " + k, e -> { e.c.iconst_2(); if (k.length() == 1) e.c.newarray(TypeKind.fromDescriptor(k)); else e.c.anewarray(ints); e.c.iconst_m1(); if (k.equals("[I")) e.c.aconst_null(); else zero(e, kd); e.c.with(ArrayStoreInstruction.of(Opcode.valueOf(l + "ASTORE"))); }));
    }
    t.add(new Throwing("aastore of what does not fit", e -> e.c.iconst_1().anewarray(CD_Integer).iconst_0().ldc("s").aastore()));
    t.add(new Throwing("arraylength of null", e -> e.c.aload(0).checkcast(ints).arraylength().pop()));
    t.add(new Throwing("idiv", e -> e.c.iconst_5().iload(1).idiv().pop()));
    t.add(new Throwing("irem", e -> e.c.iconst_5().iload(1).irem().pop()));
    t.add(new Throwing("ldiv", e -> e.c.lload(2).iload(1).i2l().ldiv().pop2()));
    t.add(new Throwing("lrem", e -> e.c.lload(2).iload(1).i2l().lrem().pop2()));
    t.add(new Throwing("idiv by a constant", e -> e.c.iconst_5().iconst_0().idiv().pop()));
    t.add(new Throwing("getfield", e -> e.c.aload(0).checkcast(point).getfield(point, "x", CD_int).pop()));
    t.add(new Throwing("putfield", e -> e.c.aload(0).checkcast(point).iconst_1().putfield(point, "x", CD_int)));
    t.add(new Throwing("getfield of a missing class", e -> e.c.aconst_null().getfield(nowhere, "x", CD_int).pop()));
    t.add(new Throwing("getstatic of a missing class", e -> e.c.getstatic(nowhere, "x", CD_int).pop()));
    t.add(new Throwing("invokevirtual", e -> e.c.aload(0).invokevirtual(CD_Object, "hashCode", none).pop()));
    t.add(new Throwing("invokevirtual with arguments", e -> e.c.aload(0).checkcast(CD_String).iconst_1().iconst_2().invokevirtual(CD_String, "substring", MethodTypeDesc.of(CD_String, CD_int, CD_int)).pop()));
    t.add(new Throwing("invokevirtual of a final method", e -> e.c.aload(0).invokevirtual(CD_Object, "getClass", MethodTypeDesc.of(CD_Class)).pop()));
    t.add(new Throwing("invokeinterface", e -> e.c.aload(0).checkcast(list).invokeinterface(list, "size", none).pop()));
    t.add(new Throwing("invokeinterface on what is none", e -> e.c.ldc("s").invokeinterface(list, "size", none).pop()));
    t.add(new Throwing("invokespecial", e -> e.c.aload(0).checkcast(e.self).invokespecial(Gen.CASE, "hashCode", none).pop()));
    t.add(new Throwing("invokestatic of a missing method", e -> e.c.invokestatic(CD_Integer, "nothing", none).pop()));
    t.add(new Throwing("invokestatic that throws", e -> { e.c.ldc("no number"); e.call(CD_Integer, "parseInt", "(Ljava/lang/String;)I"); e.c.pop(); }));
    t.add(new Throwing("invokevirtual that throws", e -> e.c.ldc("abc").iconst_5().invokevirtual(CD_String, "charAt", MethodTypeDesc.of(CD_char, CD_int)).pop()));
    t.add(new Throwing("a native that throws", e -> { e.c.ldc("abc").iconst_0().ldc("abc").iconst_0().iconst_1(); e.call(ClassDesc.of("java.lang.System"), "arraycopy", "(" + OBJ + "I" + OBJ + "II)V"); }));
    t.add(new Throwing("new of a missing class", e -> e.c.new_(nowhere).pop()));
    t.add(new Throwing("newarray of a negative length", e -> e.c.iload(1).iconst_4().isub().newarray(TypeKind.INT).pop()));
    t.add(new Throwing("anewarray of a negative length", e -> e.c.iload(1).iconst_4().isub().anewarray(CD_String).pop()));
    t.add(new Throwing("multianewarray of a negative length", e -> e.c.iconst_1().iload(1).iconst_4().isub().multianewarray(CD_int.arrayType(2), 2).pop()));
    t.add(new Throwing("checkcast", e -> e.c.ldc("s").checkcast(CD_Integer).pop()));
    t.add(new Throwing("instanceof of a missing class", e -> e.c.ldc("s").instanceOf(nowhere).pop()));
    t.add(new Throwing("ldc of a missing class", e -> e.c.ldc(nowhere).pop()));
    t.add(new Throwing("monitorenter", e -> e.c.aload(0).monitorenter()));
    t.add(new Throwing("monitorexit of null", e -> e.c.aload(0).monitorexit()));
    t.add(new Throwing("monitorexit of what was not locked", e -> e.c.ldc("s").monitorexit()));
    t.add(new Throwing("athrow", e -> { e.c.new_(CD_Exception).dup().ldc("t").invokespecial(CD_Exception, "<init>", MethodTypeDesc.of(CD_void, CD_String)).athrow(); }));
    t.add(new Throwing("athrow of null", e -> e.c.aload(0).checkcast(CD_Throwable).athrow()));
    t.add(new Throwing("a stack that runs over", e -> e.c.iconst_0().invokestatic(e.self, "forever", MethodTypeDesc.of(CD_int, CD_int)).pop()));
    for (Throwing x : t) for (int how = 0; how < 3; how++) {
      int h = how; boolean ends = x.what.startsWith("athrow");
      g.add("throw", x.what + new String[] {", caught here", ", not caught", ", deep in small methods"}[how], h == 2 ? "(" + OBJ + "IJ)I" : "(" + OBJ + "IJ)J", e -> {
        CodeBuilder c = e.c;
        if (h == 2) {
          // Three small methods, which are copied into this one, and something done before.
          c.iconst_3().invokestatic(Gen.S, "log", MethodTypeDesc.of(CD_void, CD_int)).aload(0).iload(1).lload(2).invokestatic(e.self, "outer", MethodTypeDesc.of(CD_int, CD_Object, CD_int, CD_long)).iconst_1().iadd(); e.ret(I); return;
        }
        e.sum(4);
        Label from = c.newLabel(), to = c.newLabel(), hd = c.newLabel();
        // Locals that only compiled code has by then, and values below on the stack.
        c.iload(1).bipush(9).iadd().istore(6).lload(2).loadConstant(3L).lmul().lstore(7).loadConstant(1.25f).fstore(9).loadConstant(-7.5).dstore(10).ldc("held").astore(12);
        c.iinc(6, 5).bipush(11).loadConstant(12L).ldc("below");
        if (h == 0) c.labelBinding(from);
        x.body.emit(e);
        if (!ends) {
          c.iinc(6, 1); e.eat(A); e.eat(J); e.eat(I);
          e.retSum();
        }
        if (h == 0) {
          c.labelBinding(to).labelBinding(hd); e.eat(A); c.iload(6); e.eat(I); c.lload(7); e.eat(J); c.fload(9); e.eat(F); c.dload(10); e.eat(D); c.aload(12); e.eat(A); e.retSum();
          c.exceptionCatchAll(from, to, hd);
        }
      }, List.of(new Object[] {null, 0, 5L}, new Object[] {null, 3, -9L}), (x.what.contains("monitorenter") ? Gen.Opt.of().no("L") : Gen.Opt.of()).locals(9).also(b -> {
        b.withMethodBody("forever", MethodTypeDesc.of(CD_int, CD_int), 9, c -> c.iload(0).iconst_1().iadd().invokestatic(b_self(x, h), "forever", MethodTypeDesc.of(CD_int, CD_int)).iconst_1().iadd().ireturn());
        if (h != 2) return;
        ClassDesc self = b_self(x, h); MethodTypeDesc mt = MethodTypeDesc.of(CD_int, CD_Object, CD_int, CD_long);
        b.withMethodBody("outer", mt, 9, c -> c.aload(0).iload(1).lload(2).invokestatic(self, "middle", mt).iconst_1().iadd().ireturn());
        b.withMethodBody("middle", mt, 9, c -> c.bipush(8).aload(0).iload(1).lload(2).invokestatic(self, "inner", mt).isub().ireturn());
        b.withMethodBody("inner", mt, 9, c -> { x.body.emit(new Gen.E(c, self, 4)); if (!ends) c.iload(1).ireturn(); });
      }));
    }
  }
  /** The class being made is the family's newest. */
  static ClassDesc b_self(Throwing x, int h) { return ClassDesc.of("b.throw" + g.perFamily.get("throw")); }
  static void zero(Gen.E e, TypeKind k) { switch (k) { case INT -> e.c.iconst_0(); case LONG -> e.c.lconst_0(); case FLOAT -> e.c.fconst_0(); case DOUBLE -> e.c.dconst_0(); default -> e.c.aconst_null(); } }

  // ---- sizes ----

  static void sizes() {
    List<Object[]> v = Gen.each(0, 1, -77);
    // The code's bytes: the compiler takes 8,000.
    for (int size : new int[] {7990, 7999, 8000, 8001, 20000, 65000, 65535}) g.add("size", "a method of " + size + " bytes", "(I)I", e -> {
      CodeBuilder c = e.c; int left = size - 2, k = 0;
      if (size > 32000) { while (left >= 3) { c.iinc(0, k++ % 7); left -= 3; } }
      else {
        // A loop over all of it: a jump back as far as it goes.
        Label head = c.newLabel(), out = c.newLabel(); c.iconst_0().istore(1).labelBinding(head).iinc(1, 1).iload(1).iconst_3().if_icmpgt(out); left -= 2 + 3 + 2 + 3 + 3;
        while (left >= 3) { c.iinc(0, k++ % 7); left -= 3; }
        for (; left > 0; left--) c.nop();
        c.goto_(head).labelBinding(out); left = 0;
      }
      for (; left > 0; left--) c.nop();
      c.iload(0); e.ret(I);
    }, v, Gen.Opt.of().big().locals(1));
    // How many blocks: 1,500. A row of conditions is nested as deep as it is long.
    for (int blocks : new int[] {100, 700, 1400, 1498, 1499, 1500, 1501}) {
      g.add("size", "a row of conditions, " + blocks + " blocks", "(I)I", e -> {
        CodeBuilder c = e.c; int n = (blocks - 1) / 2;
        for (int i = 0; i < n; i++) { Label s = c.newLabel(); if (n > 1000 || blocks > 1300) { c.iload(0).ifne(s).iinc(0, i & 63).labelBinding(s); } else c.iload(0).iconst_1().iand().ifne(s).iinc(0, i & 63).labelBinding(s); }
        if (blocks % 2 == 0) { Label s = c.newLabel(); c.goto_(s).labelBinding(s); }
        c.iload(0); e.ret(I);
      }, v, Gen.Opt.of().big());
      g.add("size", "a row of conditions that all end in one place, " + blocks + " blocks", "(I)I", e -> {
        CodeBuilder c = e.c; Label out = c.newLabel();
        for (int i = 0; i < blocks - 1; i++) c.iinc(0, 1).iload(0).ifeq(out);
        c.labelBinding(out).iload(0); e.ret(I);
      }, v, Gen.Opt.of().big());
      g.add("size", "a switch of " + (blocks - 3) + " cases, each its own block", "(I)I", e -> {
        CodeBuilder c = e.c; int n = blocks > 800 ? 0 : blocks - 3; if (n == 0) { c.iload(0); e.ret(I); return; }
        Label out = c.newLabel(), d = c.newLabel(); List<SwitchCase> cases = new ArrayList<>(); Label[] l = new Label[n];
        for (int i = 0; i < n; i++) cases.add(SwitchCase.of(i, l[i] = c.newLabel()));
        c.iload(0).tableswitch(0, n - 1, d, cases);
        for (int i = 0; i < n; i++) { c.labelBinding(l[i]).iinc(0, i % 100); if (i % 3 == 0) c.goto_w(out); }
        c.labelBinding(d).iinc(0, -1).labelBinding(out).iload(0); e.ret(I);
      }, v, Gen.Opt.of().big());
      g.add("size", "loops one after the other, " + blocks + " blocks", "(I)I", e -> {
        CodeBuilder c = e.c; int n = (blocks - 1) / 2; if (n > 600) n = 600;
        for (int i = 0; i < n; i++) { Label h = c.newLabel(); c.iconst_2().istore(1).labelBinding(h).iinc(0, 1).iinc(1, -1).iload(1).ifgt(h); }
        c.iload(0); e.ret(I);
      }, v, Gen.Opt.of().big().locals(1));
    }
    // The same where the stack is nearly used up already when it is compiled.
    for (int blocks : new int[] {700, 1490}) for (int deep : new int[] {100, 1000, 3000}) {
      ClassDesc self = g.nextName("deep");
      g.add("deep", "a row of " + blocks + " blocks first called " + deep + " calls down", "(I)I", e -> { e.noLoop(); e.c.iload(0).loadConstant(deep).invokestatic(self, "down", MethodTypeDesc.of(CD_int, CD_int, CD_int)); e.ret(I); }, v, Gen.Opt.of().also(b -> {
        b.withMethodBody("down", MethodTypeDesc.of(CD_int, CD_int, CD_int), 9, c -> { Label l = c.newLabel(); c.iload(1).ifle(l).iload(0).iload(1).iconst_1().isub().invokestatic(self, "down", MethodTypeDesc.of(CD_int, CD_int, CD_int)).iconst_1().iadd().ireturn().labelBinding(l).iload(0).invokestatic(self, "wide", MethodTypeDesc.of(CD_int, CD_int)).ireturn(); });
        b.withMethodBody("wide", MethodTypeDesc.of(CD_int, CD_int), 9, c -> { for (int i = 0; i < blocks / 2; i++) { Label s = c.newLabel(); c.iload(0).ifne(s).iinc(0, i & 63).labelBinding(s); } c.iload(0).ireturn(); });
      }));
    }
    // Arguments up to 255 slots, of each type and mixed.
    for (String ts : new String[] {"I", "J", "F", "D", "A", "IJFDA", "BZSC"}) for (int slots : new int[] {8, 64, 255}) {
      StringBuilder sig = new StringBuilder("("); List<Object> args = new ArrayList<>(); String kinds = ""; int used = 0;
      for (int i = 0; ; i++) { char k = ts.charAt(i % ts.length()); int w = k == 'J' || k == 'D' ? 2 : 1; if (used + w > slots) break; used += w; sig.append(k == 'A' ? OBJ : "" + k); kinds += k; args.add("BZSC".indexOf(k) >= 0 ? (Object) (k == 'Z' ? i & 1 : i) : Ops.value(k, i)); }
      String ks = kinds;
      // The caller has a value of its own beside them, so the loop's count would be one too many.
      g.add("size", slots + " slots of arguments, " + ts, sig + ")J", e -> { e.sum(e.params); int at = 0; for (char k : ks.toCharArray()) { TypeKind kd = Ops.kind(k); e.c.loadLocal(kd, at); e.eat(kd); at += kd.slotSize(); } e.retSum(); }, Gen.one(args.toArray()), slots == 255 ? Gen.Opt.of().locals(2).no("L") : Gen.Opt.of().locals(2));
    }
    // Locals.
    for (int locals : new int[] {255, 256, 257, 5000, 30000, 65000}) g.add("size", locals + " locals", "(I)I", e -> {
      CodeBuilder c = e.c; Label h = c.newLabel(), out = c.newLabel(); int last = locals - 1;
      c.iload(0).istore(last).ldc("in the last but one").astore(last - 1).iconst_0().istore(1).labelBinding(h).iload(1).bipush(20).if_icmpge(out).iinc(last, 3).iload(1); e.far(); c.iload(last).ixor().istore(last).iinc(1, 1).goto_(h).labelBinding(out).aload(last - 1).checkcast(CD_String).invokevirtual(CD_String, "length", MethodTypeDesc.of(CD_int)).iload(last).iadd(); e.ret(I);
    }, v, Gen.Opt.of().big().locals(locals));
    // A deep expression stack: over a call, a jump and an exception.
    for (int deep : new int[] {60, 64, 100, 1000, 2500}) for (char k : "IJFDA".toCharArray()) g.add("size", "a stack " + deep + " deep of " + k, "(I)J", e -> {
      CodeBuilder c = e.c; e.sum(1); Label other = c.newLabel(), join = c.newLabel();
      for (int i = 0; i < deep; i++) { switch (k) { case 'I' -> c.iload(0).loadConstant(i).iadd(); case 'J' -> c.iload(0).i2l(); case 'F' -> c.iload(0).i2f(); case 'D' -> c.dconst_1(); default -> c.ldc("s" + i % 9); } if (deep > 1000 && i > 1000 && k == 'I') { c.pop(); c.iload(0); } }
      c.iload(0); e.far(); e.eat(I); c.iload(0).ifeq(other).iinc(0, 1).goto_(join).labelBinding(other).iinc(0, 2).labelBinding(join);
      if (deep >= 1000) { int n = deep;   // added up where they lie, for the code to stay short
        while (n > 0) { switch (k) { case 'I' -> { if (n >= 2) { c.iadd(); n--; } else { e.eat(I); n--; } } case 'J' -> { if (n >= 2) { c.lxor(); n--; } else { e.eat(J); n--; } } case 'F' -> { if (n >= 2) { c.fadd(); n--; } else { e.eat(F); n--; } } case 'D' -> { if (n >= 2) { c.dadd(); n--; } else { e.eat(D); n--; } } default -> { if (n > 20) { c.pop2(); n -= 2; } else { e.eat(A); n--; } } } }
      } else for (int i = 0; i < deep; i++) e.eat(Ops.kind(k));
      e.retSum();
    }, v, (deep >= 1000 ? Gen.Opt.of().big() : Gen.Opt.of()).locals(2));
  }
}
