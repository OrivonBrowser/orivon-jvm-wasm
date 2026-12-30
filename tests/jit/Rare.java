// release: 27
// timeout: 120
// What the compiler refuses or leaves to the interpreter, in the middle of code that it does make: methods too large for it, with too many blocks, loops with two entries, the
// subroutines of old class files, constants that others compute, classes that are not there yet or are being initialised, frames of some thousand slots. And first bytes of methods that
// look like those of a getter and are not.
import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import java.util.function.*;
import static java.lang.constant.ConstantDescs.*;

public class Rare {
  static final MethodHandles.Lookup L = MethodHandles.lookup(); static final int S = ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC; static final MethodTypeDesc II = MethodTypeDesc.of(CD_int, CD_int);
  interface Asked { Object ask(int i) throws Throwable; }
  static void rounds(String what, int n, Asked f) {
    long r = 0; Map<String, Integer> thrown = new TreeMap<>();
    for (int i = 0; i < n; i++) try { r = r * 31 + String.valueOf(f.ask(i)).hashCode(); } catch (Throwable t) { thrown.merge(t.getClass().getSimpleName(), 1, Integer::sum); }
    System.out.println(what + " " + Long.toHexString(r) + (thrown.isEmpty() ? "" : " " + thrown));
  }
  static Class<?> define(String name, int version, Consumer<ClassBuilder> c) throws Exception { return L.defineClass(ClassFile.of().build(ClassDesc.of(name), b -> { if (version > 0) b.withVersion(version, 0); c.accept(b); })); }
  static MethodHandle ii(Class<?> c, String n) throws Exception { return L.findStatic(c, n, MethodType.methodType(int.class, int.class)); }

  static void large() throws Exception {
    Class<?> c = define("Sizes", 0, b -> {
      for (int size : new int[] { 7990, 8010, 30000 }) b.withMethodBody("bytes" + size, II, S, x -> { for (int i = 0; i < size / 5; i++) x.iinc(0, i % 100 - 50).nop().nop(); x.iload(0).ireturn(); });
      for (int blocks : new int[] { 1400, 1600 }) b.withMethodBody("blocks" + blocks, II, S, x -> { for (int i = 0; i < blocks; i++) { Label l = x.newLabel(); if (i % 2 == 0) x.goto_(l); else x.nop(); x.labelBinding(l); if (i < 60) x.iinc(0, i); } x.iload(0).ireturn(); });
      // Many that a dispatch may go to, and each goes on into the next.
      b.withMethodBody("wide", II, S, x -> { List<SwitchCase> cases = new ArrayList<>(); List<Label> at = new ArrayList<>(); Label d = x.newLabel(); for (int i = 0; i < 700; i++) { Label l = x.newLabel(); at.add(l); cases.add(SwitchCase.of(i, l)); }
        x.iload(0).tableswitch(0, 699, d, cases); for (Label l : at) x.labelBinding(l).iinc(0, 1); x.labelBinding(d).iload(0).ireturn(); });
      // A frame of 5,000 variables, and one with a stack of 900.
      b.withMethodBody("variables", II, S, x -> { x.iload(0).istore(4990).iconst_0().istore(4000); Label e = x.newLabel(); x.iload(0).ifle(e).iload(0).iconst_1().isub().invokestatic(ClassDesc.of("Sizes"), "variables", II).istore(4000).labelBinding(e).iload(4000).iload(4990).iadd().ireturn(); });
      b.withMethodBody("stack", II, S, x -> { for (int i = 0; i < 900; i++) x.iload(0).loadConstant(i).ixor(); for (int i = 0; i < 899; i++) x.iadd(); x.invokestatic(ClassDesc.of("Sizes"), "bytes7990", II).ireturn(); });
      // Many variables that live across a loop, some of whose rounds end in the middle.
      b.withMethodBody("two_ways", II, S, x -> { Label a = x.newLabel(), m = x.newLabel(); x.iconst_0().istore(1).iload(0).iconst_1().iand().ifeq(m).labelBinding(a).iinc(1, 3).labelBinding(m).iinc(1, 1).iload(1).bipush(50).if_icmplt(a).iload(1).ireturn(); });
    });
    for (String n : new String[] { "bytes7990", "bytes8010", "bytes30000", "blocks1400", "blocks1600", "wide", "stack", "two_ways" }) { MethodHandle h = ii(c, n); rounds(n, 600, i -> (int) h.invokeExact(i * 3 - 5)); }
    MethodHandle v = ii(c, "variables"); rounds("variables", 600, i -> (int) v.invokeExact(i % 13)); rounds("too many variables", 3, i -> (int) v.invokeExact(1000000)); rounds("variables again", 300, i -> (int) v.invokeExact(i % 13));
  }
  static void subroutines() throws Exception {
    Class<?> c = define("Old", 48, b -> {
      b.withMethodBody("sub", II, S, x -> { Label s = x.newLabel(); x.iconst_0().istore(1).with(DiscontinuedInstruction.JsrInstruction.of(s)).iinc(1, 5).with(DiscontinuedInstruction.JsrInstruction.of(s)).iload(1).ireturn().labelBinding(s).astore(2).iload(1).iload(0).iadd().istore(1).with(DiscontinuedInstruction.RetInstruction.of(2)); });
      b.withMethodBody("sub_in_a_loop", II, S, x -> { Label s = x.newLabel(), t = x.newLabel(), e = x.newLabel(); x.iconst_0().istore(1).labelBinding(t).iload(0).ifle(e).iinc(0, -1).with(DiscontinuedInstruction.JsrInstruction.of(s)).goto_(t).labelBinding(e).iload(1).ireturn().labelBinding(s).astore(2).iinc(1, 7).with(DiscontinuedInstruction.RetInstruction.of(2)); });
      b.withMethodBody("large_ldc", MethodTypeDesc.of(CD_String), S, x -> x.ldc("a text").areturn());
    });
    for (String n : new String[] { "sub", "sub_in_a_loop" }) { MethodHandle h = ii(c, n); rounds(n, 600, i -> (int) h.invokeExact(i % 40)); }
    MethodHandle h = ii(c, "sub_in_a_loop"); rounds("a long one", 5, i -> (int) h.invokeExact(4000 + i));
  }
  public static Object bootstrap(MethodHandles.Lookup l, String name, Class<?> type) { return switch (name) { case "none" -> null; case "text" -> "computed"; case "number" -> 77; case "long" -> 1L << 50; case "double" -> 0.75; case "bool" -> true; default -> throw new IllegalStateException(name); }; }
  static void constants() throws Exception {
    DirectMethodHandleDesc how = MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, ClassDesc.of("Rare"), "bootstrap", MethodTypeDesc.of(CD_Object, CD_MethodHandles_Lookup, CD_String, CD_Class)); String[] names = { "none", "text", "number", "long", "double", "bool", "bad" }; ClassDesc[] types = { CD_Object, CD_String, CD_int, CD_long, CD_double, CD_boolean, CD_String };
    Class<?> c = define("Constants", 0, b -> { for (int i = 0; i < names.length; i++) { int n = i; b.withMethodBody(names[i], MethodTypeDesc.of(types[i]), S, x -> x.ldc(DynamicConstantDesc.ofNamed(how, names[n], types[n])).return_(TypeKind.from(types[n]))); }
      b.withMethodBody("null_and_more", MethodTypeDesc.of(CD_int, CD_int), S, x -> { Label l = x.newLabel(); x.ldc(DynamicConstantDesc.ofNamed(how, "none", CD_Object)).ifnull(l).iinc(0, 1000).labelBinding(l).iload(0).ireturn(); });
      b.withMethodBody("type", MethodTypeDesc.of(CD_Object), S, x -> x.ldc(MethodTypeDesc.of(CD_int, CD_String)).areturn()).withMethodBody("handle", MethodTypeDesc.of(CD_Object), S, x -> x.ldc(MethodHandleDesc.ofMethod(DirectMethodHandleDesc.Kind.STATIC, CD_Math, "abs", II)).areturn()).withMethodBody("class_", MethodTypeDesc.of(CD_Object), S, x -> x.ldc(ClassDesc.of("Rare$Later")).areturn());
      b.withMethodBody("no_class", MethodTypeDesc.of(CD_Object), S, x -> x.ldc(ClassDesc.of("NotThere")).areturn()); });
    for (int i = 0; i < names.length; i++) { MethodHandle h = L.findStatic(c, names[i], MethodType.methodType(switch (i) { case 0 -> Object.class; case 2 -> int.class; case 3 -> long.class; case 4 -> double.class; case 5 -> boolean.class; default -> String.class; })); rounds("constant " + names[i], 600, k -> h.invoke()); }
    MethodHandle n = ii(c, "null_and_more"); rounds("null and more", 600, i -> (int) n.invokeExact(i)); for (String s : new String[] { "type", "handle", "class_", "no_class" }) { MethodHandle h = L.findStatic(c, s, MethodType.methodType(Object.class)); rounds("constant " + s, 600, i -> String.valueOf((Object) h.invokeExact()).replaceAll("@.*", "")); }
  }
  static final ClassDesc CD_Math = ClassDesc.of("java.lang.Math");
  static class Later { static int n = 4; int k = 2; static int add(int i) { return n += i & 1; } }
  static class Failing { static int n; static { n = 1; if (n > 0) throw new IllegalStateException("not ready"); } static int get() { return n; } int k; }
  /** Its own methods and fields are hot before it is ready. */
  static class Busy { static int n; static final int[] table = new int[300]; static { for (int i = 0; i < 3000; i++) { n += one(i); table[i % 300] = twice(i); new Busy().k++; } } int k; static int one(int i) { return n & 1 ^ i & 3; } static int twice(int i) { return one(i) * 2 + n; } static int sum() { int s = n; for (int t : table) s = s * 31 + t; return s; } }
  /** The class is asked for when the code is already made. */
  static int late(int i) { if (i < 1500) return i; Later l = new Later(); return Later.add(i) + Later.n + l.k; }
  static int never(int i) { if (i < 1500) return i; return i % 2 == 0 ? Failing.get() : i % 3 == 0 ? Failing.n : new Failing().k; }
  static boolean unknown(Object o) { return o instanceof Unseen || (Unseen) o == null; }
  static class Unseen { }
  static class Slow { static volatile boolean ready; static int n; static { try { Thread.sleep(100); } catch (InterruptedException e) { } n = 5; ready = true; } static int get() { return n; } }
  static void classes() throws Exception {
    rounds("later", 3000, Rare::late); rounds("never", 3000, Rare::never); rounds("busy", 5, i -> Busy.sum()); rounds("only null", 3000, i -> unknown(null)); rounds("then others", 3000, i -> unknown(i % 7 == 0 ? new Unseen() : i % 7 == 1 ? "a" : null));
    int[] wrong = new int[1]; Thread[] all = new Thread[4]; for (int t = 0; t < 4; t++) { all[t] = new Thread(() -> { for (int i = 0; i < 1000; i++) if (Slow.get() != 5 || !Slow.ready) synchronized (wrong) { wrong[0]++; } }); all[t].start(); } for (Thread t : all) t.join(); System.out.println("too early " + wrong[0]);
  }
  static void almost() throws Exception {
    ClassDesc self = ClassDesc.of("Almost");
    Class<?> c = define("Almost", 0, b -> { b.withField("t", CD_Throwable, ClassFile.ACC_PUBLIC).withField("i", CD_int, ClassFile.ACC_PUBLIC).withField("b", CD_byte, ClassFile.ACC_PUBLIC).withField("v", CD_int, ClassFile.ACC_PUBLIC | ClassFile.ACC_VOLATILE).withField("o", CD_Object, ClassFile.ACC_PUBLIC);
      b.withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_());
      int f = ClassFile.ACC_PUBLIC | ClassFile.ACC_FINAL; b.withMethodBody("throws_", MTD_void, f, x -> x.aload(0).getfield(self, "t", CD_Throwable).athrow()).withMethodBody("nothing", MTD_void, f, x -> x.aload(0).getfield(self, "i", CD_int).return_()).withMethodBody("narrow", MethodTypeDesc.of(CD_byte), f, x -> x.aload(0).getfield(self, "i", CD_int).ireturn())
       .withMethodBody("wide", MethodTypeDesc.of(CD_int), f, x -> x.aload(0).getfield(self, "b", CD_byte).ireturn()).withMethodBody("changing", MethodTypeDesc.of(CD_int), f, x -> x.aload(0).getfield(self, "v", CD_int).ireturn()).withMethodBody("same", MethodTypeDesc.of(CD_boolean), f, x -> x.aload(0).getfield(self, "i", CD_int).ireturn());
      // A small method that takes a monitor and has no handler, and one that a goto_w is in.
      b.withMethodBody("locks", II, S, x -> x.ldc("lock").dup().monitorenter().monitorexit().iload(0).iconst_1().iadd().ireturn()).withMethodBody("goes", II, S, x -> { Label l = x.newLabel(); x.goto_w(l).labelBinding(l).iload(0).iconst_2().iadd().ireturn(); }).withMethodBody("wider", II, S, x -> x.iload(0).istore(300).iinc(300, 5).iload(300).ireturn());
      b.withMethodBody("float_first", MethodTypeDesc.of(CD_int, CD_float), S, x -> x.fload(0).fconst_1().fadd().fstore(0).fload(0).f2i().ireturn()).withMethodBody("null_this", MethodTypeDesc.of(CD_int, CD_Object), S, x -> x.aload(0).astore(0).aconst_null().astore(0).aload(0).checkcast(CD_String).invokevirtual(CD_String, "length", MethodTypeDesc.of(CD_int)).ireturn());
      b.withMethodBody("all", MethodTypeDesc.of(CD_int, self, CD_int), S, x -> { Label s = x.newLabel(), h = x.newLabel(), e = x.newLabel(); x.aload(0).iload(1).putfield(self, "i", CD_int).aload(0).iload(1).putfield(self, "b", CD_byte).aload(0).iload(1).putfield(self, "v", CD_int).aload(0).invokevirtual(self, "nothing", MTD_void).labelBinding(s).aload(0).invokevirtual(self, "throws_", MTD_void).goto_(e).labelBinding(h).pop().labelBinding(e);
        x.aload(0).invokevirtual(self, "narrow", MethodTypeDesc.of(CD_byte)).aload(0).invokevirtual(self, "wide", MethodTypeDesc.of(CD_int)).bipush(31).imul().iadd().aload(0).invokevirtual(self, "changing", MethodTypeDesc.of(CD_int)).iadd().bipush(31).imul().aload(0).invokevirtual(self, "same", MethodTypeDesc.of(CD_boolean)).iadd().bipush(31).imul()
         .iload(1).invokestatic(self, "locks", II).iadd().bipush(31).imul().iload(1).invokestatic(self, "goes", II).iadd().iload(1).i2f().invokestatic(self, "float_first", MethodTypeDesc.of(CD_int, CD_float)).iadd().iload(1).invokestatic(self, "wider", II).iadd().ireturn(); x.exceptionCatch(s, h, h, CD_Throwable); });
      // A value that a reference has in one round is no longer there in the next.
      b.withMethodBody("shared", MethodTypeDesc.of(CD_int, CD_Object, CD_int), S, x -> { Label t = x.newLabel(), e = x.newLabel(), n = x.newLabel(); x.iconst_0().istore(2).labelBinding(t).iload(1).ifle(e).aload(0).invokevirtual(CD_Object, "hashCode", MethodTypeDesc.of(CD_int)).iload(2).iadd().istore(2).iinc(1, -1).iload(1).iconst_3().if_icmpne(n).aconst_null().astore(0).labelBinding(n).goto_(t).labelBinding(e).iload(2).ireturn(); });
    });
    Object o = c.getConstructor().newInstance(); c.getField("t").set(o, new IllegalStateException("kept")); MethodHandle all = L.findStatic(c, "all", MethodType.methodType(int.class, c, int.class)); rounds("almost getters", 900, i -> (int) all.invoke(o, i * 77 - 9000));
    MethodHandle throwing = L.findVirtual(c, "throws_", MethodType.methodType(void.class)); rounds("throws", 600, i -> { throwing.invoke(o); return 1; });
    MethodHandle none = L.findStatic(c, "null_this", MethodType.methodType(int.class, Object.class)); rounds("null in the first", 600, i -> (int) none.invokeExact((Object) "abc")); MethodHandle shared = L.findStatic(c, "shared", MethodType.methodType(int.class, Object.class, int.class)); rounds("null in a round", 600, i -> (int) shared.invokeExact((Object) "abc", i % 5));
  }
  public static void main(String[] args) throws Exception { large(); subroutines(); constants(); classes(); almost(); }
}
