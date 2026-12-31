// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:TieredStopAtLevel=1 -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
// hashCode() asked through an interface of an object whose class has made it protected (only bytecode can) is an IllegalAccessError, in a hot loop as well: the small method must
// not be copied into its caller.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import static java.lang.constant.ConstantDescs.*;

public class NarrowCall {
  public interface Named { }
  static int ask(Named n) { return n.hashCode(); }
  static boolean same(Named n) { return n.equals(n); }
  static String text(Named n) { return n.toString(); }
  static int askFirst(Named n) { return n.hashCode(); }
  static Named make(String name, int flags) throws Throwable {
    ClassDesc me = ClassDesc.of(name);
    Class<?> c = MethodHandles.lookup().defineClass(ClassFile.of().build(me, b -> b.withInterfaceSymbols(ClassDesc.of("NarrowCall$Named"))
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())
      .withMethodBody("hashCode", MethodTypeDesc.of(CD_int), flags, x -> x.loadConstant(17).ireturn())
      .withMethodBody("equals", MethodTypeDesc.of(CD_boolean, CD_Object), flags, x -> x.iconst_1().ireturn())
      .withMethodBody("toString", MethodTypeDesc.of(CD_String), flags, x -> x.loadConstant("t").areturn())));
    return (Named) c.getDeclaredConstructor().newInstance();
  }
  public static void main(String[] args) throws Throwable {
    Named wide = make("Wider", ClassFile.ACC_PUBLIC), narrow = make("Narrower", ClassFile.ACC_PROTECTED);
    long sum = 0; int refused = 0;
    for (int i = 0; i < 3000; i++) try { sum += askFirst(narrow); } catch (IllegalAccessError e) { refused++; }
    for (int i = 0; i < 3000; i++) sum += askFirst(wide);
    for (int i = 0; i < 3000; i++) sum += ask(wide);
    for (int i = 0; i < 3000; i++) try { sum += ask(narrow); } catch (IllegalAccessError e) { refused++; }
    for (int i = 0; i < 3000; i++) sum += ask(wide);
    for (int i = 0; i < 3000; i++) try { sum += same(narrow) ? 1 : 0; } catch (IllegalAccessError e) { refused++; }
    for (int i = 0; i < 3000; i++) try { sum += text(narrow).length(); } catch (IllegalAccessError e) { refused++; }
    for (int i = 0; i < 3000; i++) sum += (same(wide) ? 1 : 0) + text(wide).length();
    System.out.println("sum " + sum + " refused " + refused);
  }
}
