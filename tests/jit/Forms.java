// release: 27
// timeout: 120
// vm: -Xmn2m
// What the compiler makes of forms that javac seldom or never writes. Each case is a small body, made twice: short, so that it is copied into its caller, and too long
// for that; both are called until they are compiled. A line for each is a hash of all that it gave.
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.function.*;
import static java.lang.constant.ConstantDescs.*;

public class Forms {
  /** Every case: long name(int a, long b, double c, Object o, float f). Then a sum, and what a case wants beside it. */
  static final int A = 0, B = 1, C = 3, O = 5, F = 6, SUM = 7, X = 9;
  static final ClassDesc SELF = ClassDesc.of("Made"), HOST = ClassDesc.of("Forms");
  static final MethodTypeDesc CASE = MethodTypeDesc.of(CD_long, CD_int, CD_long, CD_double, CD_Object, CD_float);
  static final int PUBLIC = ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC;
  static final Map<String, Consumer<CodeBuilder>> CASES = new LinkedHashMap<>();
  static final List<Consumer<ClassBuilder>> BESIDE = new ArrayList<>();

  // What cases call.
  public static int hash(Object o) { return o == null ? 3 : o instanceof int[] i ? i.length * 5 + i[0] : o.hashCode(); }
  static int made;
  /** The same object at another place, often: a collection happens now and then. */
  public static Object churn(Object o) { if (++made % 40 == 0) { Object[] rubbish = new Object[2000]; for (int i = 0; i < 40; i++) rubbish[i] = new byte[1000]; } return o == null ? null : new String(o.toString()); }

  /** Adds what is on top of the stack to the sum. */
  static void take(CodeBuilder x, char type) {
    switch (type) {
      case 'I' -> x.i2l();
      case 'F' -> x.invokestatic(CD_Float, "floatToRawIntBits", MethodTypeDesc.of(CD_int, CD_float)).i2l();
      case 'D' -> x.invokestatic(CD_Double, "doubleToRawLongBits", MethodTypeDesc.of(CD_long, CD_double));
      case 'A' -> x.invokestatic(HOST, "hash", MethodTypeDesc.of(CD_int, CD_Object)).i2l();
      default -> { }
    }
    x.lload(SUM).loadConstant(31L).lmul().ladd().lstore(SUM);
  }
  static ClassDesc desc(char type) { return switch (type) { case 'I' -> CD_int; case 'L' -> CD_long; case 'D' -> CD_double; case 'F' -> CD_float; default -> CD_Object; }; }
  /** A value of a type: 0 from its variable, 1 a constant, 2 a call's result, 3 computed. `n` makes it another one. */
  static void give(CodeBuilder x, char type, int how, int n) {
    if (how == 1) switch (type) { case 'I' -> x.loadConstant(n * 1000 - 3); case 'L' -> x.loadConstant(n * 0x123456789L); case 'D' -> x.loadConstant(n / 7.0); case 'F' -> x.loadConstant(n / 3f); default -> { if (n % 2 == 0) x.aconst_null(); else x.loadConstant("k" + n); } }
    else switch (type) { case 'I' -> x.iload(A); case 'L' -> x.lload(B); case 'D' -> x.dload(C); case 'F' -> x.fload(F); default -> x.aload(O); }
    if (how == 2) x.invokestatic(SELF, "same", MethodTypeDesc.of(desc(type), desc(type)));
    if (how == 3) switch (type) { case 'I' -> x.loadConstant(n).ixor(); case 'L' -> x.loadConstant((long) n).lsub(); case 'D' -> x.loadConstant(n + .5).dmul(); case 'F' -> x.loadConstant(n + .25f).fdiv(); default -> x.invokestatic(HOST, "churn", MethodTypeDesc.of(CD_Object, CD_Object)); }
  }
  static void change(CodeBuilder x) {  // of the variables: what was loaded from them stays
    x.iinc(A, 5).lload(B).loadConstant(77L).lxor().lstore(B).dload(C).dneg().dstore(C).fload(F).fneg().fstore(F).loadConstant("new").astore(O);
  }

  static void stack() {
    // Form, what is on the stack before (the last on top) and after, by places in it.
    Object[][] forms = {
      { Opcode.POP, "1", "" }, { Opcode.POP2, "11", "" }, { Opcode.POP2, "2", "" }, { Opcode.DUP, "1", "00" }, { Opcode.SWAP, "11", "10" },
      { Opcode.DUP_X1, "11", "101" }, { Opcode.DUP_X2, "111", "2012" }, { Opcode.DUP_X2, "21", "101" },
      { Opcode.DUP2, "11", "0101" }, { Opcode.DUP2, "2", "00" }, { Opcode.DUP2_X1, "111", "12012" }, { Opcode.DUP2_X1, "12", "101" },
      { Opcode.DUP2_X2, "1111", "230123" }, { Opcode.DUP2_X2, "112", "2012" }, { Opcode.DUP2_X2, "211", "12012" }, { Opcode.DUP2_X2, "22", "101" } };
    Random r = new Random(5);
    for (Object[] form : forms) for (int k = 0; k < 8; k++) {
      Opcode op = (Opcode) form[0]; String sizes = (String) form[1], after = (String) form[2];
      char[] types = new char[sizes.length()]; int[] how = new int[types.length];
      for (int i = 0; i < types.length; i++) { types[i] = sizes.charAt(i) == '2' ? "LD".charAt(r.nextInt(2)) : "IFA".charAt(r.nextInt(3)); how[i] = k < 4 ? k : r.nextInt(4); }
      CASES.put(op.name().toLowerCase() + "_" + sizes + "_" + k, x -> {
        x.iload(A);  // below all: it has to stay
        for (int i = 0; i < types.length; i++) give(x, types[i], how[i], i + 1);
        x.with(StackInstruction.of(op));
        change(x);
        for (int i = after.length() - 1; i >= 0; i--) take(x, types[after.charAt(i) - '0']);
        take(x, 'I');
      });
    }
  }
  static void flow() {
    CASES.put("goes_to_the_next", x -> { Label l = x.newLabel(); x.iload(A).ifeq(l).labelBinding(l).aload(O).invokestatic(SELF, "same", MethodTypeDesc.of(CD_Object, CD_Object)); take(x, 'A'); });
    // Where two ways meet, the stack has the same values at other places.
    CASES.put("other_places", x -> {
      Label l = x.newLabel(), m = x.newLabel();
      x.iload(A).iload(A).iconst_1().iadd().aload(O).loadConstant("low").iload(A).iconst_1().iand().ifeq(l).swap().astore(X).astore(X + 1).swap().aload(X).aload(X + 1).labelBinding(l);
      x.iload(A).iconst_2().iand().ifeq(m).swap().labelBinding(m); take(x, 'A'); take(x, 'A'); take(x, 'I'); take(x, 'I'); });
    CASES.put("other_kinds", x -> {
      Label l = x.newLabel(), e = x.newLabel();
      x.iload(A).iconst_1().iand().ifeq(l); give(x, 'L', 1, 3); give(x, 'A', 2, 1); give(x, 'D', 0, 1); give(x, 'I', 3, 9); x.goto_(e).labelBinding(l);
      give(x, 'L', 0, 3); give(x, 'A', 1, 1); give(x, 'D', 3, 1); give(x, 'I', 2, 9); x.labelBinding(e); change(x); take(x, 'I'); take(x, 'D'); take(x, 'A'); take(x, 'L'); });
    // A loop that keeps values on the stack from round to round, objects among them, which move.
    CASES.put("stack_in_a_loop", x -> {
      Label top = x.newLabel();
      x.bipush(40).istore(X).aload(O).lload(B).labelBinding(top).loadConstant(3L).lmul().iload(X).i2l().ladd().dup2().lstore(X + 1).lconst_0().lcmp().pop();
      x.invokestatic(HOST, "churn", MethodTypeDesc.of(CD_Object, CD_Object)).lload(X + 1).iinc(X, -1).iload(X).ifgt(top); take(x, 'L'); take(x, 'A'); });
    CASES.put("two_ways_into_a_loop", x -> {
      Label one = x.newLabel(), two = x.newLabel(), end = x.newLabel();
      x.bipush(9).istore(X).iload(A).iconst_1().iand().ifeq(two).labelBinding(one).iinc(X, -1).lload(SUM).iload(X).i2l().ladd().lstore(SUM)
       .labelBinding(two).iinc(X, -2).lload(SUM).loadConstant(5L).lmul().lstore(SUM).iload(X).ifgt(one).labelBinding(end); });
    CASES.put("far_goto", x -> { Label l = x.newLabel(), m = x.newLabel(), e = x.newLabel(); x.goto_w(l).labelBinding(m).iinc(A, 3).goto_w(e).labelBinding(l).iinc(A, 100).goto_w(m).labelBinding(e).iload(A); take(x, 'I'); });
    for (int n : new int[] { 0, 1, 3, 4, 5, 9, 40 }) for (int step : new int[] { 1, 3, 1000000 }) {
      if (n == 0 && step > 1) continue;
      CASES.put("lookup_" + n + "_" + step, x -> choose(x, false, n, step));
    }
    for (int n : new int[] { 1, 2, 5, 30 }) CASES.put("table_" + n, x -> choose(x, true, n, 1));
    CASES.put("lookup_ends", x -> {
      Label l = x.newLabel(), h = x.newLabel(), e = x.newLabel(), d = x.newLabel();
      x.iload(A).iconst_1().iand().ifeq(d).loadConstant(Integer.MIN_VALUE).iload(A).iconst_2().iand().ineg().ixor().lookupswitch(e, List.of(SwitchCase.of(Integer.MIN_VALUE, l), SwitchCase.of(Integer.MAX_VALUE, h), SwitchCase.of(0, h), SwitchCase.of(1, l), SwitchCase.of(2, h)))
       .labelBinding(l).iinc(A, 7).goto_(e).labelBinding(h).iinc(A, 9).goto_(e).labelBinding(d).iinc(A, 1).labelBinding(e).iload(A); take(x, 'I'); });
    // A switch that is the end of a loop: some of its ways go back.
    CASES.put("switch_goes_back", x -> {
      Label top = x.newLabel(), a = x.newLabel(), b = x.newLabel(), e = x.newLabel();
      x.bipush(30).istore(X).aload(O).astore(X + 1).labelBinding(top).aload(X + 1).invokestatic(HOST, "churn", MethodTypeDesc.of(CD_Object, CD_Object)).astore(X + 1).iinc(X, -1).iload(X).ifle(e).iload(X).bipush(7).irem()
       .tableswitch(1, 4, top, List.of(SwitchCase.of(1, a), SwitchCase.of(2, top), SwitchCase.of(4, b))).labelBinding(a).iload(X); take(x, 'I'); x.goto_(top).labelBinding(b).iinc(X, -3).iload(X).ifgt(top).labelBinding(e); x.aload(X + 1); take(x, 'A'); });
  }
  static void choose(CodeBuilder x, boolean table, int n, int step) {
    Label e = x.newLabel(), d = x.newLabel(); List<SwitchCase> cases = new ArrayList<>(); List<Label> at = new ArrayList<>();
    for (int i = 0; i < n; i++) { Label l = x.newLabel(); at.add(l); cases.add(SwitchCase.of((i - 1) * step - (i == n - 1 && n > 3 && !table ? -1 : 0), l)); }
    x.iload(A).loadConstant(step).imul();
    if (table) x.tableswitch(-1, n - 2, d, cases); else x.lookupswitch(d, cases);
    for (int i = 0; i < n; i++) { x.labelBinding(at.get(i)).loadConstant(i * 11L + 1).lstore(SUM); if (i % 3 != 1) x.goto_(e); }
    x.labelBinding(d).lload(SUM).loadConstant(500L).ladd().lstore(SUM).labelBinding(e);
  }

  /** More variables than the compiler follows (64), and than one byte can name. */
  static void many() {
    String types = "ILDFA";
    CASES.put("many_variables", x -> {
      int[] at = new int[110]; int slot = X + 1;
      for (int i = 0; i < at.length; i++) { at[i] = slot; char t = types.charAt(i % 5); slot += t == 'L' || t == 'D' ? 2 : 1; give(x, t, i % 4 == 2 && i > 20 ? 0 : i % 4, i); store(x, t, at[i]); }
      Label top = x.newLabel(); x.bipush(3).istore(X).labelBinding(top);
      for (int i = 0; i < at.length; i++) {
        char t = types.charAt(i % 5); load(x, t, at[i]);
        // Kept on the stack while the variable gets another value.
        load(x, t, at[(i + 5) % at.length]); store(x, t, at[i]);
        if (i % 11 == 4) { x.iload(at[(i + 1) / 5 * 5 % at.length]).pop(); x.aload(O).invokestatic(HOST, "churn", MethodTypeDesc.of(CD_Object, CD_Object)).astore(O); }
        take(x, t);
        if (t == 'I') { x.iinc(at[i], i * 3).iinc(at[i], -1000); }
      }
      x.iinc(X, -1).iload(X).ifgt(top); });
    // A slot that holds one type after the other, and halves of others.
    CASES.put("one_slot_many_types", x -> {
      for (int k = 0; k < 2; k++) for (int i = 0; i < 5; i++) for (int j = 0; j < 2; j++) { char t = types.charAt(i); give(x, t, (i + j + k) % 4, i + j); store(x, t, X + j); load(x, t, X + j); take(x, t); load(x, t, X + j); take(x, t); } });
  }
  static void load(CodeBuilder x, char t, int s) { switch (t) { case 'I' -> x.iload(s); case 'L' -> x.lload(s); case 'D' -> x.dload(s); case 'F' -> x.fload(s); default -> x.aload(s); } }
  static void store(CodeBuilder x, char t, int s) { switch (t) { case 'I' -> x.istore(s); case 'L' -> x.lstore(s); case 'D' -> x.dstore(s); case 'F' -> x.fstore(s); default -> x.astore(s); } }

  static void arrays() {
    // The length of an array that a variable had, on the stack while the variable gets another.
    CASES.put("lengths", x -> {
      x.iload(A).bipush(7).iand().iconst_1().iadd().newarray(TypeKind.INT).astore(X).aload(X).arraylength().aload(X).arraylength().bipush(20).newarray(TypeKind.INT).astore(X).aload(X).arraylength().aload(X).iconst_3().iaload(); take(x, 'I'); take(x, 'I'); take(x, 'I'); take(x, 'I'); });
    CASES.put("lengths_in_a_loop", x -> {
      Label top = x.newLabel(), e = x.newLabel();
      x.bipush(12).newarray(TypeKind.INT).astore(X).iconst_0().istore(X + 1).labelBinding(top).iload(X + 1).aload(X).arraylength().if_icmpge(e).aload(X).iload(X + 1).dup2().iaload().iload(A).iadd().iastore()
       .aload(X).iload(X + 1).iaload(); take(x, 'I'); x.iinc(X + 1, 1).goto_(top).labelBinding(e); });
    CASES.put("null_before_a_loop", x -> {
      Label top = x.newLabel(), e = x.newLabel(), n = x.newLabel();
      x.aconst_null().astore(X).iload(A).iconst_1().iand().ifeq(n).iconst_5().newarray(TypeKind.INT).astore(X).labelBinding(n).iconst_0().istore(X + 1).labelBinding(top).iload(X + 1).iconst_5().if_icmpge(e).aload(X).iload(X + 1).iaload(); take(x, 'I'); x.iinc(X + 1, 1).goto_(top).labelBinding(e); });
    // A boolean array takes one bit, a byte array eight.
    for (int k = 0; k < 4; k++) { int how = k; for (TypeKind t : new TypeKind[] { TypeKind.BOOLEAN, TypeKind.BYTE }) CASES.put("bits_" + t.name().toLowerCase() + "_" + k, x -> {
      x.iconst_4().newarray(t).astore(X).aload(X).iconst_2(); give(x, 'I', how, 2); x.bastore().aload(X).iconst_2().baload(); take(x, 'I'); }); }
    CASES.put("cut", x -> { x.iconst_4().newarray(TypeKind.CHAR).dup().iconst_1().lload(B).l2i().castore().iconst_1().caload(); take(x, 'I'); x.iconst_4().newarray(TypeKind.SHORT).dup().iconst_1().lload(B).l2i().sastore().iconst_1().saload(); take(x, 'I'); });
    // An index as large as a sign makes it, a length below none.
    for (int k : new int[] { -1, 4, Integer.MIN_VALUE, Integer.MAX_VALUE, 3, 0 }) for (char t : "ILDFABCSZ".toCharArray()) CASES.put("index_" + k + "_" + t, x -> {
      Label s = x.newLabel(), e = x.newLabel(), h = x.newLabel(), g = x.newLabel(), done = x.newLabel(); TypeKind kind = kind(t);
      x.iload(A).istore(X + 1).iconst_4(); if (t == 'A') x.anewarray(CD_String); else x.newarray(kind); x.astore(X).labelBinding(s);
      x.iinc(X + 1, 1).aload(X).loadConstant(k); if (t == 'A') x.loadConstant("s"); else give(x, small(t), 0, 1); x.arrayStore(kind).labelBinding(e).iinc(X + 1, 1).aload(X).loadConstant(k).labelBinding(g).arrayLoad(kind); take(x, small(t)); x.goto_(done);
      x.labelBinding(h).invokevirtual(CD_Object, "toString", MethodTypeDesc.of(CD_String)); take(x, 'A'); x.labelBinding(done).iload(X + 1); take(x, 'I'); x.exceptionCatch(s, h, h, CD_Throwable); });
    CASES.put("several_dimensions", x -> { x.iload(A).iconst_3().iand().iconst_2().iconst_3().multianewarray(CD_int.arrayType(3), 3).dup().arraylength().istore(X); Label n = x.newLabel(), e = x.newLabel();
      x.iload(X).ifeq(n).iconst_0().aaload().iconst_1().aaload().arraylength(); take(x, 'I'); x.goto_(e).labelBinding(n).pop().labelBinding(e).iload(X); take(x, 'I'); });
  }
  static TypeKind kind(char t) { return switch (t) { case 'I' -> TypeKind.INT; case 'L' -> TypeKind.LONG; case 'D' -> TypeKind.DOUBLE; case 'F' -> TypeKind.FLOAT; case 'B' -> TypeKind.BYTE; case 'C' -> TypeKind.CHAR; case 'S' -> TypeKind.SHORT; case 'Z' -> TypeKind.BOOLEAN; default -> TypeKind.REFERENCE; }; }
  static char small(char t) { return "BCSZ".indexOf(t) >= 0 ? 'I' : t; }

  static void results() {
    // A result, a field and an argument of a small type, given an int that does not fit.
    for (ClassDesc t : new ClassDesc[] { CD_boolean, CD_byte, CD_char, CD_short }) {
      String n = t.displayName(); MethodTypeDesc own = MethodTypeDesc.of(t, CD_int);
      for (boolean is_long : new boolean[] { false, true }) {
        BESIDE.add(b -> b.withMethodBody("cut_" + n + is_long, own, PUBLIC, x -> { x.iload(0).loadConstant(0x12345).ixor(); if (is_long) pad(x); x.ireturn(); }));
        CASES.put("result_" + n + (is_long ? "_called" : ""), x -> { x.iload(A).invokestatic(SELF, "cut_" + n + is_long, own); take(x, 'I'); });
      }
      BESIDE.add(b -> b.withField("s_" + n, t, PUBLIC).withField("f_" + n, t, ClassFile.ACC_PUBLIC).withField("v_" + n, t, ClassFile.ACC_PUBLIC | ClassFile.ACC_VOLATILE));
      CASES.put("field_" + n, x -> { x.new_(SELF).dup().invokespecial(SELF, INIT_NAME, MTD_void).astore(X);
        for (String f : new String[] { "f_", "v_" }) { x.aload(X).lload(B).l2i().putfield(SELF, f + n, t).aload(X).getfield(SELF, f + n, t); take(x, 'I'); }
        x.lload(B).l2i().putstatic(SELF, "s_" + n, t).getstatic(SELF, "s_" + n, t); take(x, 'I'); });
    }
    CASES.put("numbers", x -> { x.lload(B).lneg(); take(x, 'L'); x.iload(A).ineg().nop(); take(x, 'I'); x.fload(F).fneg(); take(x, 'F'); x.dload(C).dneg(); take(x, 'D'); });
    CASES.put("divisions", x -> { for (int d : new int[] { 0, 1, -1, 7 }) { Label s = x.newLabel(), e = x.newLabel(), h = x.newLabel();
      x.labelBinding(s).iload(A).loadConstant(d).idiv(); take(x, 'I'); x.lload(B).loadConstant((long) d).lrem(); take(x, 'L'); x.loadConstant(Long.MIN_VALUE).loadConstant((long) d).ldiv(); take(x, 'L'); x.loadConstant(Integer.MIN_VALUE).loadConstant(d).irem(); take(x, 'I');
      x.goto_(e).labelBinding(h).pop().iinc(A, 13).labelBinding(e); x.exceptionCatch(s, h, h, CD_ArithmeticException); } });
  }
  static final ClassDesc CD_ArithmeticException = ClassDesc.of("java.lang.ArithmeticException");
  /** 80 bytes that do nothing. */
  static void pad(CodeBuilder x) { for (int i = 0; i < 80; i++) x.nop(); }

  static byte[] make() {
    stack(); flow(); many(); arrays(); results();
    return ClassFile.of().build(SELF, b -> {
      b.withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_());
      for (char t : "ILDFA".toCharArray()) b.withMethodBody("same", MethodTypeDesc.of(desc(t), desc(t)), PUBLIC, x -> { pad(x); load(x, t, 0); x.return_(TypeKind.from(desc(t))); });
      for (var c : CASES.entrySet()) for (boolean called : new boolean[] { false, true }) {
        b.withMethodBody((called ? "called_" : "") + name(c.getKey()), CASE, PUBLIC, x -> { if (called) pad(x); x.lconst_1().lstore(SUM); c.getValue().accept(x); x.lload(SUM).lreturn(); });
        // Its caller, which is hot too.
        b.withMethodBody((called ? "all_called_" : "all_") + name(c.getKey()), MethodTypeDesc.of(CD_long, CD_int, CD_Object.arrayType()), PUBLIC, x -> {
          Label top = x.newLabel(), s = x.newLabel(), h = x.newLabel(), n = x.newLabel();
          x.lconst_0().lstore(2).iload(0).istore(4).labelBinding(top).lload(2).loadConstant(1000003L).lmul().lstore(2).labelBinding(s).lload(2)
           .iload(4).loadConstant(0x9E3779B97F4A7C15L).iload(4).i2l().lmul().iload(4).i2d().loadConstant(1.7).dmul().aload(1).iload(4).aload(1).arraylength().irem().aaload().iload(4).i2f().ldc(0.3f).fsub()
           .invokestatic(SELF, (called ? "called_" : "") + name(c.getKey()), CASE).ladd().lstore(2).goto_(n).labelBinding(h).invokevirtual(CD_Object, "toString", MethodTypeDesc.of(CD_String)).invokevirtual(CD_Object, "hashCode", MethodTypeDesc.of(CD_int)).i2l().lload(2).ladd().lstore(2)
           .labelBinding(n).iinc(4, -1).iload(4).ifge(top).lload(2).lreturn(); x.exceptionCatch(s, h, h, CD_Throwable); });
      }
      for (var more : BESIDE) more.accept(b);
    });
  }
  static String name(String s) { return s.replace('-', 'm'); }
  public static void main(String[] args) throws Throwable {
    MethodHandles.Lookup here = MethodHandles.lookup(); Class<?> made = here.defineClass(make()); Object[] objects = { "a", "bc", "def", null, "ghij" };
    MethodType all = MethodType.methodType(long.class, int.class, Object[].class); String only = args.length > 0 ? args[0] : "";
    for (String c : CASES.keySet()) {
      if (!c.startsWith(only)) continue;
      MethodHandle copied = here.findStatic(made, "all_" + name(c), all), called = here.findStatic(made, "all_called_" + name(c), all); long a = 0, b = 0;
      for (int i = 0; i < 60; i++) { a = a * 31 + (long) copied.invokeExact(i, objects); b = b * 31 + (long) called.invokeExact(i, objects); }
      System.out.println(c + " " + Long.toHexString(a) + (a == b ? "" : " and " + Long.toHexString(b)));
    }
  }
}
