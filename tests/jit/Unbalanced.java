// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.constant.ConstantDescs.*;

// Methods whose locks do not pair up, which javac never writes: a return with a lock still held, and an end of a lock that is not held, throw. Each may throw only then, and the
// same when the method is hot.
public class Unbalanced {
  static final int S = ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC; static final MethodTypeDesc T = MethodTypeDesc.of(CD_int, CD_Object, CD_int);
  public static void main(String[] args) throws Throwable {
    MethodHandles.Lookup l = MethodHandles.lookup();
    Class<?> c = l.defineClass(ClassFile.of().build(ClassDesc.of("Locks"), b -> {
      // Keeps the lock when the number divides by seven.
      b.withMethodBody("keeps", T, S, x -> { Label out = x.newLabel(); x.aload(0).monitorenter().iload(1).bipush(7).irem().ifeq(out).aload(0).monitorexit().labelBinding(out).iload(1).ireturn(); });
      b.withMethodBody("keepsNothing", MethodTypeDesc.of(CD_void, CD_Object, CD_int), S, x -> { Label out = x.newLabel(); x.aload(0).monitorenter().iload(1).bipush(7).irem().ifeq(out).aload(0).monitorexit().labelBinding(out).return_(); });
      // Ends the lock twice then.
      b.withMethodBody("twice", T, S, x -> { Label out = x.newLabel(); x.aload(0).monitorenter().aload(0).monitorexit().iload(1).bipush(7).irem().ifne(out).aload(0).monitorexit().labelBinding(out).iload(1).ireturn(); });
      // A synchronized method that lets go of its own lock.
      b.withMethodBody("lets", T, S | ClassFile.ACC_SYNCHRONIZED, x -> { Label out = x.newLabel(); x.iload(1).bipush(7).irem().ifne(out).ldc(ClassDesc.of("Locks")).monitorexit().labelBinding(out).iload(1).ireturn(); });
    }));
    for (String name : new String[] { "keeps", "keepsNothing", "twice", "lets" }) {
      boolean nothing = name.equals("keepsNothing");
      MethodHandle h = l.findStatic(c, name, MethodType.methodType(nothing ? void.class : int.class, Object.class, int.class));
      Object lock = new Object(); long sum = 0; Map<String, Integer> thrown = new TreeMap<>(); int held = 0;
      // A thread for each name: what it still holds goes with it.
      for (int i = 0; i < 3000; i++) {
        try { if (nothing) { h.invokeExact(lock, i); sum += i; } else sum += (int) h.invokeExact(lock, i); }
        catch (Throwable e) { thrown.merge(e.getClass().getSimpleName(), 1, Integer::sum); }
        if (Thread.holdsLock(lock)) { held++; lock = new Object(); }
      }
      System.out.println(name + " " + sum + " " + thrown + " held after " + held);
    }
  }
}
