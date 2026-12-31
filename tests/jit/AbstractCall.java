// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
// A class that lacks a method its superclass left abstract (compiled apart, or made by hand): each call of it is an AbstractMethodError, hot or not, and the empty abstract method
// must not be copied into the caller as if it were its code.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import static java.lang.constant.ConstantDescs.*;

public class AbstractCall {
  public abstract static class Base { public abstract void touch(); public abstract int value(); }
  public static final class Whole extends Base { int n; public void touch() { n++; } public int value() { return n; } }
  static int ask(Base b) { b.touch(); return b.value(); }
  public static void main(String[] args) throws Throwable {
    ClassDesc me = ClassDesc.of("Lacking"), base = ClassDesc.of("AbstractCall$Base");
    Base lacking = (Base) MethodHandles.lookup().defineClass(ClassFile.of().build(me, b -> b.withSuperclass(base)
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(base, INIT_NAME, MTD_void).return_()))).getDeclaredConstructor().newInstance();
    Base whole = new Whole(); long sum = 0; int refused = 0;
    for (int i = 0; i < 3000; i++) try { sum += ask(lacking); } catch (AbstractMethodError e) { refused++; }
    for (int i = 0; i < 3000; i++) sum += ask(whole);
    for (int i = 0; i < 3000; i++) try { sum += ask(lacking); } catch (AbstractMethodError e) { refused++; }
    System.out.println("sum " + sum + " refused " + refused);
    try { ask(lacking); } catch (AbstractMethodError e) { System.out.println(e.getMessage().contains("touch") && e.getMessage().contains("AbstractCall$Base")); }
    try { Base.class.getMethod("value").invoke(lacking); } catch (java.lang.reflect.InvocationTargetException e) { System.out.println(e.getCause().getClass().getName()); }
    try { System.out.println((int) MethodHandles.lookup().findVirtual(Base.class, "value", MethodType.methodType(int.class)).invokeExact(lacking)); }
    catch (AbstractMethodError e) { System.out.println("handle refused"); }
  }
}
