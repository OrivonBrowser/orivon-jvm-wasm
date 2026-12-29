// release: 27
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import static java.lang.constant.ConstantDescs.*;
// A long method that calls itself, is compiled, and only then, some calls deep, gets to a branch that it had not taken before.
public class GoesRound {
  static final ClassDesc SELF = ClassDesc.of("Made"), NEW = ClassDesc.of("GoesRound$Late");
  static final MethodTypeDesc IZI = MethodTypeDesc.of(CD_int, CD_int, CD_boolean);
  public static class Late { static int calls; public static void call() { calls++; } }
  static class Loader extends ClassLoader { Loader() { super(GoesRound.class.getClassLoader()); } Class<?> define(byte[] b) { return defineClass("Made", b, 0, b.length); } }
  /** static int f(int depth, boolean late) { if (depth <= 0) return 0; int s = 0; s ^= ++s, `wide` times; if (late) Late.call(); return s + f(depth - 1, late); } */
  static byte[] make(int wide) {
    return ClassFile.of().build(SELF, b -> b.withFlags(ClassFile.ACC_PUBLIC).withMethodBody("f", IZI, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> {
      Label go = x.newLabel(), no = x.newLabel();
      x.iload(0).ifgt(go).iconst_0().ireturn().labelBinding(go).iconst_0().istore(2);
      for (int i = 0; i < wide; i++) x.iload(2).iinc(2, 1).iload(2).ixor().istore(2);
      x.iload(1).ifeq(no).invokestatic(NEW, "call", MTD_void).labelBinding(no);
      x.iload(2).iload(0).iconst_1().isub().iload(1).invokestatic(SELF, "f", IZI).iadd().ireturn(); }));
  }
  public static void main(String[] a) throws Throwable {
    int wide = a.length > 0 ? Integer.parseInt(a[0]) : 700, depth = a.length > 1 ? Integer.parseInt(a[1]) : 200;
    MethodHandle f = MethodHandles.lookup().findStatic(new Loader().define(make(wide)), "f", MethodType.methodType(int.class, int.class, boolean.class));
    for (int i = 0; i < 30000; i++) { int r = (int) f.invokeExact(2, false); }
    System.out.println(depth + " deep, as before: " + (int) f.invokeExact(depth, false));
    System.out.println(depth + " deep, by the new branch: " + (int) f.invokeExact(depth, true) + ", " + Late.calls + " calls");
  }
}
