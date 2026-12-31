// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:TieredStopAtLevel=1 -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
// A final getter that reads a field its class does not have (classes compiled apart) throws NoSuchFieldError on every call. A hot caller must not copy it in: it knows nothing
// of the field, and would read the start of the object.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import static java.lang.constant.ConstantDescs.*;

public class MissingField {
  public static void main(String[] args) throws Throwable {
    ClassDesc me = ClassDesc.of("Holed"); MethodTypeDesc get = MethodTypeDesc.of(CD_byte), ask = MethodTypeDesc.of(CD_int, me);
    Class<?> c = MethodHandles.lookup().defineClass(ClassFile.of().build(me, b -> b
      .withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_())
      .withMethodBody("get", get, ClassFile.ACC_PUBLIC | ClassFile.ACC_FINAL, x -> x.aload(0).getfield(me, "value", CD_byte).ireturn())
      .withMethodBody("ask", ask, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> x.aload(0).invokevirtual(me, "get", get).ireturn())));
    Object holed = c.getDeclaredConstructor().newInstance();
    MethodHandle h = MethodHandles.lookup().findStatic(c, "ask", MethodType.methodType(int.class, c)).asType(MethodType.methodType(int.class, Object.class));
    long sum = 0; int missing = 0;
    for (int i = 0; i < 6000; i++) try { sum += (int) h.invokeExact(holed); } catch (NoSuchFieldError e) { missing++; }
    System.out.println("sum " + sum + " missing " + missing);
  }
}
