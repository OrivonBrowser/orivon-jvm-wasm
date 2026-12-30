// release: 27
// timeout: 120
// Classes that go, and others that come where they were: compiled code and what it remembers of receivers must not mix them up.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.ref.*;
import java.util.function.*;
import static java.lang.constant.ConstantDescs.*;

public class Unloaded {
  static class Loader extends ClassLoader {
    Loader() { super(Unloaded.class.getClassLoader()); }
    Class<?> define(byte[] b) { return defineClass(null, b, 0, b.length); }
  }
  /** class Gen implements IntUnaryOperator { applyAsInt(x) { return help(x) + k; } static help(x) { return x * k; } } */
  static byte[] make(int k) {
    ClassDesc self = ClassDesc.of("Gen"), op = ClassDesc.of("java.util.function.IntUnaryOperator");
    MethodTypeDesc type = MethodTypeDesc.of(CD_int, CD_int);
    return ClassFile.of().build(self, b -> b.withInterfaceSymbols(op)
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())
      .withMethodBody("help", type, ClassFile.ACC_STATIC, x -> { x.iload(0).loadConstant(k).imul(); for (int i = 0; i < 40; i++) x.iinc(0, 1); x.iload(0).ixor().ireturn(); })
      // Of one that goes too: what an interface's call remembers, and a method that is not compiled for its size.
      .withMethodBody("ask", MethodTypeDesc.of(CD_int, op, CD_int), ClassFile.ACC_STATIC | ClassFile.ACC_PUBLIC, x -> { for (int i = 0; i < 80; i++) x.nop(); x.aload(0).iload(1).invokeinterface(op, "applyAsInt", type).ireturn(); })
      .withMethodBody("large", type, ClassFile.ACC_STATIC | ClassFile.ACC_PUBLIC, x -> { for (int i = 0; i < 3000; i++) x.iinc(0, 1); x.iload(0).ireturn(); })
      .withMethodBody("applyAsInt", type, ClassFile.ACC_PUBLIC, x -> x.iload(1).invokestatic(self, "help", type).loadConstant(k).iadd().ireturn()));
  }
  static int hot(IntUnaryOperator f, int n) { int t = 0; for (int i = 0; i < n; i++) t = t * 31 + f.applyAsInt(i); return t; }
  static int slow(int k, int n) { int t = 0; for (int i = 0; i < n; i++) t = t * 31 + ((i * k ^ i + 40) + k); return t; }
  public static void main(String[] args) throws Exception {
    int wrong = 0;
    ReferenceQueue<ClassLoader> queue = new ReferenceQueue<>();
    java.util.List<Reference<?>> kept = new java.util.ArrayList<>();
    for (int g = 0; g < 60; g++) {
      Loader l = new Loader();
      IntUnaryOperator f = (IntUnaryOperator) l.define(make(g * 7 + 3)).getDeclaredConstructor().newInstance();
      if (hot(f, 3000) != slow(g * 7 + 3, 3000)) wrong++;
      var ask = f.getClass().getMethod("ask", IntUnaryOperator.class, int.class); var large = f.getClass().getMethod("large", int.class); IntUnaryOperator[] many = { f, x -> x + 1, x -> x * 2, x -> x ^ 3, x -> -x, x -> 7 };
      for (int i = 0; i < 700; i++) { if ((int) ask.invoke(null, many[i < 300 ? 0 : i % 6], i) != many[i < 300 ? 0 : i % 6].applyAsInt(i)) wrong++; if ((int) large.invoke(null, i) != i + 3000) wrong++; }
      ask = null; large = null; many = null;
      kept.add(new PhantomReference<>(l, queue));
      l = null; f = null;
      if (g % 4 == 3) System.gc();
    }
    int gone = 0;
    for (int i = 0; i < 20 && gone < 40; i++) { System.gc(); while (queue.poll() != null) gone++; }
    System.out.println("wrong: " + wrong + ", most are gone: " + (gone >= 40));
  }
}
