// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:-UseWasmJIT
// Two calls from the same place, the first of a method with few variables and the second of one with thousands. What the engine's stack was asked for on behalf of the first is not
// enough for the second, at whatever depth the first one asked: a call that takes it for enough ends in a StackOverflowError on a stack that is nearly empty.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import static java.lang.constant.ConstantDescs.*;

public class WideAfterSmall {
  static final int VARIABLES = 3600; static final MethodTypeDesc II = MethodTypeDesc.of(CD_int, CD_int);
  static MethodHandle pair;
  /** pair(x): small(x), then wide(x), both from the same frame with the same depth of its stack. */
  static Class<?> make() throws Exception {
    ClassDesc me = ClassDesc.of("WidePair");
    return MethodHandles.lookup().defineClass(ClassFile.of().build(me, c -> c
      .withMethodBody("small", II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.iload(0).iconst_1().iadd().ireturn())
      .withMethodBody("wide", II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> {
        for (int i = 1; i <= VARIABLES; i++) x.iload(0).loadConstant(i).ixor().istore(i);
        x.iload(0); for (int i = 1; i <= VARIABLES; i++) x.iload(i).iadd(); x.ireturn(); })
      .withMethodBody("pair", II, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x ->
        x.iload(0).invokestatic(me, "small", II).istore(1).iload(0).invokestatic(me, "wide", II).iload(1).iadd().ireturn())));
  }
  static int down(int depth) throws Throwable { return depth == 0 ? (int) pair.invokeExact(3) : down(depth - 1) + 1; }
  public static void main(String[] args) throws Throwable {
    pair = MethodHandles.lookup().findStatic(make(), "pair", MethodType.methodType(int.class, int.class));
    int one = (int) pair.invokeExact(3), good = 0, ended = 0;
    for (int d = 0; d < 1500; d++) try { if (down(d) == one + d) good++; } catch (StackOverflowError e) { ended++; }
    System.out.println("pair " + one + " right " + good + " overflowed " + ended);
  }
}
