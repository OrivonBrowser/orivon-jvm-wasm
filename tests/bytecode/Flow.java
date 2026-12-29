import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.util.*;

import static java.lang.constant.ConstantDescs.*;

/**
 * Random control flow, one program for each seed: blocks that jump to one another, each with a stack of its own on entry and one
 * local whose type changes from block to block, instructions of all kinds between, ranges with handlers, and a number of steps
 * after which it ends. `flow`: a jump back goes only to a block that dominates (loops with shared heads, several ways back and out).
 * `knot`: jumps go anywhere, so loops are entered in several places.
 */
final class Flow {
  static final TypeKind I = Gen.I, J = Gen.J, F = Gen.F, D = Gen.D, A = Gen.A;
  static void all(Gen g, int from, int to) {
    for (int s = from; s <= to; s++) {
      for (boolean knot : new boolean[] {false, true}) {
        if (knot && s % 3 != 0) continue;
        int seed = s;
        Gen.Opt o = Gen.Opt.of().locals(200);
        if (s % 7 == 0) o.version(49);  // the verifier without maps
        ClassDesc self = g.nextName(knot ? "knot" : "flow");
        g.add(knot ? "knot" : "flow", "seed " + seed, "(IIJLjava/lang/Object;)J", e -> new Flow(seed, knot, self).emit(e),
          List.of(new Object[] {3, 40, 5L, "x"}, new Object[] {-7, 300, -1L << 33, null}, new Object[] {0, 1, 0L, 9}, new Object[] {123456789, 900, Long.MAX_VALUE, "yy"}), o.also(new Flow(seed, knot, self)::helpers));
      }
    }
  }

  // Locals: 0 int, 1 steps left, 2 long, 4 object; then these.
  static final int I2 = 5, F1 = 6, D1 = 7, ARR = 9, OBJS = 10, PUN = 11, EX = 13, ACC = 14, MANY = 16;
  final Random r; final boolean knot; final ClassDesc self; final int n, many; final int seed;
  final int[][] targets; final char[][] entry; final char[] pun; final int[] handler;
  Label[] at; Label exit; CodeBuilder c; Gen.E e;
  final List<Character> st = new ArrayList<>();
  char[] base = {};

  Flow(int seed, boolean knot, ClassDesc self) {
    this.seed = seed; this.knot = knot; this.self = self;
    r = new Random(seed * 7919L + (knot ? 1 : 0));
    n = 2 + r.nextInt(r.nextInt(8) == 0 ? 40 : 12);
    many = r.nextInt(4) == 0 ? 40 + r.nextInt(40) : 0;  // locals past those that the compiler keeps
    targets = new int[n][]; entry = new char[n][]; pun = new char[n]; handler = new int[n];
    long[] dom = new long[n]; boolean[] reached = new boolean[n]; dom[0] = 1; reached[0] = true;
    for (int b = 0; b < n; b++) {
      int k = switch (r.nextInt(10)) { case 0, 1 -> 1; case 2 -> 3 + r.nextInt(5); default -> 2; };
      targets[b] = new int[k];
      for (int i = 0; i < k; i++) {
        int t;
        if (knot) t = r.nextInt(n);
        else if (i == 0 && b + 1 < n) t = b + 1;                            // all are reached
        else if (r.nextInt(5) < 2 && reached[b]) { int d; do d = r.nextInt(b + 1); while ((dom[b] >> d & 1) == 0); t = d; }
        else t = b + 1 < n ? b + 1 + r.nextInt(n - b - 1) : -1;
        targets[b][i] = t;
        if (t > b) { dom[t] = reached[t] ? dom[t] & dom[b] : dom[b]; dom[t] |= 1L << t; reached[t] = true; }
      }
      char[] types = {'I', 'J', 'F', 'D', 'A'};
      entry[b] = new char[b == 0 || r.nextInt(3) > 0 ? 0 : 1 + r.nextInt(4)];
      for (int i = 0; i < entry[b].length; i++) entry[b][i] = types[r.nextInt(5)];
      pun[b] = types[r.nextInt(5)];
      handler[b] = r.nextInt(4) == 0 ? r.nextInt(n) : -1;
    }
  }

  void helpers(ClassBuilder b) {
    b.withField("si", CD_int, 9); b.withField("sj", CD_long, 9); b.withField("so", CD_Object, 9); b.withField("sv", CD_int, 0x49);
    b.withMethodBody("small", MethodTypeDesc.ofDescriptor("(IJ)I"), 9, c -> c.iload(0).lload(1).l2i().ixor().iconst_3().imul().ireturn());
    b.withMethodBody("pick", MethodTypeDesc.ofDescriptor("(ILjava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"), 9, c -> { Label no = c.newLabel(); c.iload(0).iconst_1().iand().ifeq(no).aload(1).areturn().labelBinding(no).aload(2).areturn(); });
    b.withMethodBody("deep", MethodTypeDesc.ofDescriptor("([II)I"), 9, c -> { Label no = c.newLabel(); c.iload(1).ifge(no).iconst_m1().ireturn().labelBinding(no).aload(0).iload(1).iaload().iload(1).lconst_1().invokestatic(self, "small", MethodTypeDesc.ofDescriptor("(IJ)I")).ireturn(); });
    b.withMethodBody("put", MethodTypeDesc.ofDescriptor("([III)V"), 9, c -> c.aload(0).iload(1).iload(2).iastore().iload(2).putstatic(self, "si", CD_int).return_());
  }

  void emit(Gen.E e) {
    this.e = e; c = e.c;
    r.setSeed(seed * 104729L);
    c.iconst_1().putstatic(self, "si", CD_int).lconst_1().putstatic(self, "sj", CD_long).aconst_null().putstatic(self, "so", CD_Object).iconst_2().putstatic(self, "sv", CD_int);
    c.iload(0).istore(I2).loadConstant(1.5f).fstore(F1).loadConstant(2.25).dstore(D1);
    c.bipush(8).newarray(TypeKind.INT).astore(ARR).iconst_4().anewarray(CD_Object).astore(OBJS);
    for (int i = 0; i < 8; i++) c.aload(ARR).loadConstant(i).iload(0).loadConstant(i * i).iadd().iastore();
    c.aconst_null().astore(EX);
    e.sum(ACC);
    for (int i = 0; i < many; i++) { c.loadConstant(i).i2l(); switch (i % 3) { case 0 -> c.l2i().istore(MANY + 2 * i); case 1 -> c.lstore(MANY + 2 * i); default -> c.l2d().dstore(MANY + 2 * i); } }
    at = new Label[n]; for (int i = 0; i < n; i++) at[i] = c.newLabel();
    exit = c.newLabel();
    fresh(pun[0]); c.storeLocal(Ops.kind(pun[0]), PUN);
    c.goto_w(at[0]);
    List<Integer> order = new ArrayList<>(); for (int i = 0; i < n; i++) order.add(i);
    if (r.nextInt(3) == 0) Collections.shuffle(order, r);  // where a block stands does not say when it runs
    for (int b : order) block(b);
    // The end: everything goes into the answer.
    c.labelBinding(exit);
    c.iload(0); e.eat(I); c.iload(I2); e.eat(I); c.lload(2); e.eat(J); c.fload(F1); e.eatNumber(F); c.dload(D1); e.eatNumber(D); c.aload(4); e.eat(A); c.aload(ARR); e.eat(A); c.aload(EX); e.eat(A);
    c.getstatic(self, "si", CD_int); e.eat(I); c.getstatic(self, "sj", CD_long); e.eat(J); c.getstatic(self, "so", CD_Object); e.eat(A); c.getstatic(self, "sv", CD_int); e.eat(I);
    for (int i = 0; i < 4; i++) { c.aload(OBJS).loadConstant(i).aaload(); e.eat(A); }
    for (int i = 0; i < many; i++) { TypeKind k = i % 3 == 0 ? I : i % 3 == 1 ? J : D; c.loadLocal(k, MANY + 2 * i); if (k == D) e.eatNumber(D); else e.eat(k); }
    e.retSum();
  }

  void block(int b) {
    base = entry[b]; st.clear(); for (char k : base) st.add(k);
    Label from = c.newLabel(), to = c.newLabel();
    c.labelBinding(at[b]);
    c.labelBinding(from);
    c.iinc(1, -1);
    // The local of this block's type.
    c.loadLocal(Ops.kind(pun[b]), PUN); st.add(pun[b]);
    int ops = 1 + r.nextInt(6);
    for (int i = 0; i < ops; i++) op();
    if (r.nextInt(3) == 0) { fresh(pun[b]); c.storeLocal(Ops.kind(pun[b]), PUN); }
    while (st.size() > entry[b].length) eatTop();
    // What lies there still is of the types it came with, though the values may be others.
    Label stay = c.newLabel();
    c.iload(1).ifgt(stay);
    List<Character> keep = new ArrayList<>(st);
    while (!st.isEmpty()) eatTop();
    c.goto_w(exit).labelBinding(stay);
    st.addAll(keep);
    int[] t = targets[b];
    if (t.length == 1) { jump(b, t[0]); }
    else if (t.length == 2) {
      Label other = c.newLabel();
      condition(other);
      jump(b, t[1]);
      st.clear(); st.addAll(keep);
      c.labelBinding(other); jump(b, t[0]);
    } else {
      Label[] go = new Label[t.length]; for (int i = 0; i < go.length; i++) go[i] = c.newLabel();
      List<SwitchCase> cases = new ArrayList<>();
      boolean table = r.nextBoolean(); int low = r.nextInt(3) == 0 ? -2 : 0;
      Label[] direct = new Label[t.length];
      for (int i = 0; i < t.length; i++) {
        boolean same = t[i] >= 0 && Arrays.equals(entry[t[i]], entry[b]) && pun[t[i]] == pun[b];
        direct[i] = same ? at[t[i]] : go[i];
      }
      for (int i = 1; i < t.length; i++) cases.add(SwitchCase.of(table ? low + i : i * i * 77 - 300, direct[i]));
      c.iload(r.nextBoolean() ? 0 : I2).loadConstant(table ? 7 : 1023).iand();
      if (table) c.tableswitch(low + 1, low + t.length - 1, direct[0], cases); else { c.loadConstant(300).isub(); c.lookupswitch(direct[0], cases); }
      for (int i = 0; i < t.length; i++) if (direct[i] == go[i]) { st.clear(); st.addAll(keep); c.labelBinding(go[i]); jump(b, t[i]); }
    }
    c.labelBinding(to);
    if (handler[b] >= 0) {
      Label h = c.newLabel(); c.labelBinding(h);
      c.dup().astore(EX); st.clear(); st.add('A'); eatTop();
      Label stay2 = c.newLabel(); c.iload(1).ifgt(stay2).goto_w(exit).labelBinding(stay2);
      jump(-1, handler[b]);
      c.exceptionCatch(from, to, h, r.nextInt(4) == 0 ? ClassDesc.of("java.lang.RuntimeException") : CD_Throwable);
    }
  }
  /** To a block, with the stack and the local as it wants them. */
  void jump(int from, int to) {
    if (to < 0) { while (!st.isEmpty()) eatTop(); c.goto_w(exit); return; }
    char[] want = entry[to];
    boolean same = st.size() == want.length;
    for (int i = 0; same && i < want.length; i++) same = st.get(i) == want[i];
    if (!same) { while (!st.isEmpty()) eatTop(); for (char k : want) fresh(k); }
    if (from < 0 || pun[from] != pun[to]) { fresh(pun[to]); c.storeLocal(Ops.kind(pun[to]), PUN); }
    if (r.nextInt(3) == 0) c.goto_w(at[to]); else c.goto_(at[to]);
  }
  void eatTop() { char k = st.remove(st.size() - 1); if (k == 'F' || k == 'D') e.eatNumber(Ops.kind(k)); else e.eat(Ops.kind(k)); }

  void condition(Label t) {
    switch (r.nextInt(9)) {
      case 0 -> c.iload(0).iconst_1().iand().ifeq(t);
      case 1 -> c.iload(0).iload(I2).if_icmplt(t);
      case 2 -> c.lload(2).lconst_0().lcmp().ifge(t);
      case 3 -> c.fload(F1).fconst_1().fcmpl().ifgt(t);
      case 4 -> c.dload(D1).dconst_0().dcmpg().ifle(t);
      case 5 -> c.aload(4).ifnull(t);
      case 6 -> c.aload(4).aload(EX).if_acmpne(t);
      case 7 -> c.iload(1).loadConstant(1 + r.nextInt(7)).irem().ifne(t);
      default -> c.iload(I2).ifgt(t);
    }
  }

  /** Any value of the type. */
  void fresh(char k) {
    int w = r.nextInt(5);
    switch (k) {
      case 'I' -> { switch (w) { case 0 -> c.loadConstant(r.nextInt()); case 1 -> c.iload(0); case 2 -> c.iload(I2); case 3 -> c.aload(ARR).iload(0).bipush(7).iand().iaload(); default -> c.getstatic(self, "si", CD_int); } }
      case 'J' -> { switch (w) { case 0 -> c.loadConstant(r.nextLong()); case 1 -> c.iload(0).i2l(); case 2 -> c.getstatic(self, "sj", CD_long); default -> c.lload(2); } }
      case 'F' -> { switch (w) { case 0 -> c.loadConstant(r.nextFloat() * 100); case 1 -> c.iload(0).i2f(); default -> c.fload(F1); } }
      case 'D' -> { switch (w) { case 0 -> c.loadConstant(r.nextGaussian() * 1e6); case 1 -> c.lload(2).l2d(); default -> c.dload(D1); } }
      default -> { switch (w) { case 0 -> c.aload(4); case 1 -> c.aload(EX); case 2 -> c.iload(0).invokestatic(CD_Integer, "valueOf", MethodTypeDesc.of(CD_Integer, CD_int)); case 3 -> c.ldc("s" + r.nextInt(5)); default -> c.aload(OBJS).iload(0).iconst_3().iand().aaload(); } }
    }
  }

  static final String[] SHUFFLES = {"DUP", "DUP_X1", "DUP_X2", "DUP2", "DUP2_X1", "DUP2_X2", "SWAP", "POP", "POP2"};
  static final String[] INT_OPS = {"IADD", "ISUB", "IMUL", "IAND", "IOR", "IXOR", "ISHL", "ISHR", "IUSHR", "IDIV", "IREM"}, LONG_OPS = {"LADD", "LSUB", "LMUL", "LAND", "LOR", "LXOR", "LDIV", "LREM"};
  void op() {
    switch (r.nextInt(27)) {
      case 0, 1, 2 -> { // a shuffle of what is there, which may reach below what this block pushed
        String o = SHUFFLES[r.nextInt(SHUFFLES.length)];
        List<Character> after = new ArrayList<>(st);
        if (st.size() < 14 && Ops.apply(o, after) && starts(after)) { c.with(StackInstruction.of(Opcode.valueOf(o))); st.clear(); st.addAll(after); } else { char k = "IJFDA".charAt(r.nextInt(5)); fresh(k); st.add(k); }
      }
      case 3 -> { char k = "IJFDA".charAt(r.nextInt(5)); fresh(k); st.add(k); }
      case 4 -> c.iinc(r.nextBoolean() ? 0 : I2, r.nextInt(200) - 100);
      case 5, 6 -> { fresh('I'); fresh('I'); c.with(OperatorInstruction.of(Opcode.valueOf(INT_OPS[r.nextInt(INT_OPS.length)]))).istore(r.nextBoolean() ? 0 : I2); }
      case 7 -> { fresh('J'); fresh('J'); c.with(OperatorInstruction.of(Opcode.valueOf(LONG_OPS[r.nextInt(LONG_OPS.length)]))).lstore(2); }
      case 8 -> { fresh('J'); fresh('I'); c.lushr().lstore(2); }
      case 9 -> { fresh('F'); fresh('F'); if (r.nextBoolean()) c.fmul(); else c.fsub(); c.fstore(F1); }
      case 10 -> { fresh('D'); fresh('D'); if (r.nextBoolean()) c.dadd(); else c.ddiv(); c.dstore(D1); }
      case 11 -> { c.aload(ARR); fresh('I'); if (r.nextInt(6) > 0) c.bipush(7).iand(); fresh('I'); c.iastore(); }
      case 12 -> { c.aload(ARR); fresh('I'); if (r.nextInt(6) > 0) c.bipush(7).iand(); c.iaload().istore(I2); }
      case 13 -> { c.aload(OBJS).loadConstant(r.nextInt(4)); fresh('A'); c.aastore(); }
      case 14 -> { fresh('I'); fresh('J'); c.invokestatic(self, "small", MethodTypeDesc.ofDescriptor("(IJ)I")).istore(0); }
      case 15 -> { fresh('I'); e.far(); c.istore(I2); }
      case 16 -> { fresh('I'); fresh('A'); fresh('A'); c.invokestatic(self, "pick", MethodTypeDesc.ofDescriptor("(ILjava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;")).astore(4); }
      case 17 -> { c.aload(ARR); fresh('I'); if (r.nextInt(5) > 0) c.bipush(7).iand(); c.invokestatic(self, "deep", MethodTypeDesc.ofDescriptor("([II)I")).istore(I2); }
      case 18 -> { c.aload(ARR); fresh('I'); if (r.nextInt(5) > 0) c.bipush(7).iand(); fresh('I'); c.invokestatic(self, "put", MethodTypeDesc.ofDescriptor("([III)V")); }
      case 19 -> { fresh('J'); c.putstatic(self, "sj", CD_long); fresh('A'); c.putstatic(self, "so", CD_Object); }
      case 20 -> { fresh('I'); c.putstatic(self, "sv", CD_int).getstatic(self, "sv", CD_int).istore(I2); }
      case 21 -> { fresh('A'); c.instanceOf(r.nextBoolean() ? CD_String : ClassDesc.of("java.lang.Comparable")).istore(I2); }
      case 22 -> { fresh('A'); c.dup().astore(4); if (r.nextInt(4) == 0) c.checkcast(CD_String).invokevirtual(CD_String, "length", MethodTypeDesc.of(CD_int)).istore(I2); else c.pop(); }
      case 23 -> { c.bipush(8).newarray(TypeKind.INT).dup().iconst_1(); fresh('I'); c.iastore().astore(ARR); }
      case 24 -> { if (many > 0) { int i = r.nextInt(many), j = r.nextInt(many / 3) * 3; TypeKind k = i % 3 == 0 ? I : i % 3 == 1 ? J : D; fresh("IJD".charAt(i % 3)); c.loadLocal(k, MANY + 2 * i).with(OperatorInstruction.of(k == I ? Opcode.IADD : k == J ? Opcode.LADD : Opcode.DADD)).storeLocal(k, MANY + 2 * i).iinc(MANY + 2 * j, 3); } else c.iinc(0, 1); }
      case 25 -> { fresh('A'); c.astore(4).aload(4).monitorenter().iinc(I2, 5).aload(4).monitorexit(); }
      default -> { fresh('D'); c.d2i().istore(I2); fresh('F'); c.f2l().lstore(2); }
    }
  }
  /** The types that the block began with stay below. */
  boolean starts(List<Character> l) { if (l.size() < base.length) return false; for (int i = 0; i < base.length; i++) if (l.get(i) != base[i]) return false; return true; }
}
