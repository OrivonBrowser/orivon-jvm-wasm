// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

// Small methods that look like what the compiler has a short way for, and are not. One is as long as a getter and throws the field it reads. The other is a call of an interface's own
// private method on an object that is not of the interface, which javac never writes and which has to throw.
public class ChecksKept {
  static final class Holds { RuntimeException boom = new IllegalStateException("boom"); Object raise() { throw boom; } Object get() { return boom; } }
  static Object raises(Holds h) { return h.raise(); }
  static Object gets(Holds h) { return h.get(); }
  public static void main(String[] args) throws Throwable {
    Holds h = new Holds(); int thrown = 0, got = 0;
    for (int i = 0; i < 5000; i++) { try { raises(h); got++; } catch (IllegalStateException e) { thrown++; } if (gets(h) == h.boom) got++; }
    System.out.println("thrown " + thrown + " got " + got);

    ClassDesc face = ClassDesc.of("Face"), of = ClassDesc.of("Of"); MethodTypeDesc own = MethodTypeDesc.of(CD_int), ask = MethodTypeDesc.of(CD_int, CD_Object);
    MethodHandles.Lookup l = MethodHandles.lookup();
    Class<?> i = l.defineClass(ClassFile.of().build(face, b -> b.withFlags(ClassFile.ACC_INTERFACE | ClassFile.ACC_ABSTRACT | ClassFile.ACC_PUBLIC)
        .withMethodBody("own", own, ClassFile.ACC_PRIVATE, x -> x.bipush(7).ireturn())
        .withMethodBody("ask", ask, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.aload(0).invokespecial(face, "own", own, true).ireturn())));
    Class<?> c = l.defineClass(ClassFile.of().build(of, b -> b.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(face)
        .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())));
    Object one = c.getDeclaredConstructor().newInstance(), other = new Object();
    MethodHandle asks = l.findStatic(i, "ask", MethodType.methodType(int.class, Object.class));
    int sum = 0; Map<String, Integer> refused = new TreeMap<>();
    for (int k = 0; k < 5000; k++) try { sum += (int) asks.invokeExact(k % 5 == 4 ? other : one); } catch (Throwable e) { refused.merge(e.getClass().getSimpleName(), 1, Integer::sum); }
    System.out.println("asked " + sum + " " + refused);
  }
}
