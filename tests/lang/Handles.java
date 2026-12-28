import java.lang.invoke.*;

public class Handles {
  static int add(int a, int b) { return a + b; }
  String name = "n";
  volatile int v;
  public static void main(String[] args) throws Throwable {
    MethodHandles.Lookup l = MethodHandles.lookup();
    MethodHandle add = l.findStatic(Handles.class, "add", MethodType.methodType(int.class, int.class, int.class));
    System.out.println((int) add.invokeExact(2, 3));
    MethodHandle inc = MethodHandles.insertArguments(add, 0, 1);
    System.out.println((int) inc.invoke(41));
    MethodHandle len = l.findVirtual(String.class, "length", MethodType.methodType(int.class));
    System.out.println((int) len.invoke("four"));
    MethodHandle upper = l.findVirtual(String.class, "toUpperCase", MethodType.methodType(String.class));
    System.out.println((String) MethodHandles.filterReturnValue(upper, l.findVirtual(String.class, "concat", MethodType.methodType(String.class, String.class)).bindTo(">").asType(MethodType.methodType(String.class, String.class))).invoke("ab"));
    MethodHandle test = l.findStatic(Handles.class, "add", MethodType.methodType(int.class, int.class, int.class));
    Object r = test.invokeWithArguments(10, 20); System.out.println(r);
    VarHandle vh = l.findVarHandle(Handles.class, "v", int.class);
    Handles h = new Handles();
    System.out.println(vh.compareAndSet(h, 0, 5) + " " + vh.getAndAdd(h, 3) + " " + h.v);
    VarHandle arr = MethodHandles.arrayElementVarHandle(long[].class); long[] a = new long[4]; arr.setVolatile(a, 2, 9L); System.out.println(a[2]);
    VarHandle bytes = MethodHandles.byteArrayViewVarHandle(int[].class, java.nio.ByteOrder.BIG_ENDIAN); byte[] b = new byte[8]; bytes.set(b, 1, 0x01020304); System.out.println(java.util.Arrays.toString(b));
    MethodHandle ctor = l.findConstructor(StringBuilder.class, MethodType.methodType(void.class, String.class));
    System.out.println(((StringBuilder) ctor.invoke("made")).reverse());
    System.out.println((String) MethodHandles.guardWithTest(MethodHandles.constant(boolean.class, false), MethodHandles.constant(String.class, "a"), MethodHandles.constant(String.class, "b")).invoke());
    try { add.invoke("x", "y"); } catch (ClassCastException | WrongMethodTypeException e) { System.out.println("rejected"); }
  }
}
