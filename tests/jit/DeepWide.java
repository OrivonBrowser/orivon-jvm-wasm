// release: 27
// timeout: 120
// Recursion of methods with very many variables that are all in use: the engine's own stack, of which nobody tells how much is left, takes far more for such a call than for another, and the
// call may be the one that ends it. Alone, by turns with small methods, and from every depth of those, each has to end in a StackOverflowError or give what it gives.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

public class DeepWide {
  static final int[] SIZES = { 60, 400, 900 }; static final MethodTypeDesc II = MethodTypeDesc.of(CD_int, CD_int); static final MethodType TYPE = MethodType.methodType(int.class, int.class);
  /** wide<n>: gives n variables a value of its argument, calls `next` with one less unless it is 0, and adds all up. */
  static Class<?> make() throws Exception {
    ClassDesc me = ClassDesc.of("Wide");
    return MethodHandles.lookup().defineClass(ClassFile.of().build(me, c -> { for (int size : SIZES) for (String kind : new String[] { "own", "turns" }) c.withMethodBody(kind + size, II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> {
      Label end = x.newLabel(); for (int i = 1; i <= size; i++) x.iload(0).loadConstant(i).ixor().istore(i);
      x.iload(0).ifle(end).iload(0).iconst_1().isub().invokestatic(kind.equals("own") ? me : ClassDesc.of("DeepWide"), kind.equals("own") ? "own" + size : "small" + size, II).iload(0).iadd().istore(0).labelBinding(end);
      x.iload(0); for (int i = 1; i <= size; i++) x.iload(i).iadd(); x.ireturn(); }); }));
  }
  static final MethodHandle[] turns = new MethodHandle[SIZES.length];
  static int turn(int which, int n) { try { return (int) turns[which].invokeExact(n); } catch (RuntimeException | Error e) { throw e; } catch (Throwable e) { throw new Error(e); } }
  public static int small60(int n) { return n % 7 != 0 && n > 0 ? small60(n - 1) + 1 : turn(0, n - 1); }
  public static int small400(int n) { return n % 13 != 0 && n > 0 ? small400(n - 1) + 1 : turn(1, n - 1); }
  public static int small900(int n) { return n % 29 != 0 && n > 0 ? small900(n - 1) + 1 : turn(2, n - 1); }
  /** From one depth after another, so that the wide call comes at every distance from the end. */
  static int from(MethodHandle h, int depth, int n) throws Throwable { return depth == 0 ? (int) h.invokeExact(n) : from(h, depth - 1, n) + 1; }
  public static void main(String[] args) throws Throwable {
    Class<?> c = make(); MethodHandles.Lookup l = MethodHandles.lookup(); Map<String, MethodHandle> all = new LinkedHashMap<>();
    for (int i = 0; i < SIZES.length; i++) { all.put("own" + SIZES[i], l.findStatic(c, "own" + SIZES[i], TYPE)); all.put("turns" + SIZES[i], turns[i] = l.findStatic(c, "turns" + SIZES[i], TYPE)); }
    for (var e : all.entrySet()) {
      MethodHandle h = e.getValue(); long sum = 0; for (int i = 0; i < 400; i++) sum = sum * 31 + (int) h.invokeExact(i % 12);
      int ended = 0, whole = 0; for (int i = 0; i < 6; i++) try { sum += (int) h.invokeExact(10_000_000); } catch (StackOverflowError x) { ended++; }
      Thread t = new Thread(null, () -> { }, "none"); t.start(); t.join();
      for (int d = 0; d < 600; d += 7) if (from(h, d, 5) == (int) h.invokeExact(5) + d) whole++;
      System.out.println(e.getKey() + " " + sum + " ended " + ended + " whole " + whole);
    }
  }
}
