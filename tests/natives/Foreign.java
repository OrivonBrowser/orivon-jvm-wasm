// release: 27
// vm: --enable-native-access=ALL-UNNAMED
import java.lang.foreign.*;
import java.lang.invoke.*;

public class Foreign {
  static int compare(MemorySegment a, MemorySegment b) { return Integer.compare(a.get(ValueLayout.JAVA_INT, 0), b.get(ValueLayout.JAVA_INT, 0)); }
  static MethodHandle call(String name, FunctionDescriptor d, Linker.Option... o) { Linker l = Linker.nativeLinker(); return l.downcallHandle(l.defaultLookup().find(name).orElseThrow(), d, o); }
  public static void main(String[] args) throws Throwable {
    MemoryLayout size = Linker.nativeLinker().canonicalLayouts().get("size_t");
    try (Arena a = Arena.ofConfined()) {
      Object n = call("strlen", FunctionDescriptor.of(size, ValueLayout.ADDRESS)).invokeWithArguments(a.allocateFrom("eleven here")); System.out.println(((Number) n).longValue());
      System.out.println((double) call("pow", FunctionDescriptor.of(ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE, ValueLayout.JAVA_DOUBLE)).invokeExact(2.0, 10.0));
      System.out.println((int) call("toupper", FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)).invokeExact((int) 'q'));
      System.out.println((long) call("llabs", FunctionDescriptor.of(ValueLayout.JAVA_LONG, ValueLayout.JAVA_LONG)).invokeExact(-(1L << 40)));
      MemorySegment ints = a.allocateFrom(ValueLayout.JAVA_INT, 5, 3, 9, 1, 7);
      MethodHandle m = MethodHandles.lookup().findStatic(Foreign.class, "compare", MethodType.methodType(int.class, MemorySegment.class, MemorySegment.class));
      AddressLayout p = ValueLayout.ADDRESS.withTargetLayout(ValueLayout.JAVA_INT);
      MemorySegment up = Linker.nativeLinker().upcallStub(m, FunctionDescriptor.of(ValueLayout.JAVA_INT, p, p), a);
      Class<?> s = size.equals(ValueLayout.JAVA_LONG) || size.byteSize() == 8 ? long.class : int.class; Object five = s == long.class ? (Object) 5L : (Object) 5, four = s == long.class ? (Object) 4L : (Object) 4;
      call("qsort", FunctionDescriptor.ofVoid(ValueLayout.ADDRESS, size, size, ValueLayout.ADDRESS)).invokeWithArguments(ints, five, four, up);
      System.out.println(java.util.Arrays.toString(ints.toArray(ValueLayout.JAVA_INT)));
      MemorySegment out = a.allocate(100); FunctionDescriptor d = FunctionDescriptor.of(ValueLayout.JAVA_INT, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_INT, ValueLayout.JAVA_DOUBLE, ValueLayout.ADDRESS);
      System.out.println((int) call("sprintf", d, Linker.Option.firstVariadicArg(2)).invokeExact(out, a.allocateFrom("%d %.3f %s"), 42, 1.5, a.allocateFrom("text")) + " " + out.getString(0));
      System.out.println(Linker.nativeLinker().defaultLookup().find("no_such_function").isPresent());
      StructLayout div = MemoryLayout.structLayout(ValueLayout.JAVA_INT.withName("quot"), ValueLayout.JAVA_INT.withName("rem"));
      MemorySegment r = (MemorySegment) call("div", FunctionDescriptor.of(div, ValueLayout.JAVA_INT, ValueLayout.JAVA_INT)).invokeExact((SegmentAllocator) a, 17, 5); System.out.println(r.get(ValueLayout.JAVA_INT, 0) + " " + r.get(ValueLayout.JAVA_INT, 4));
    }
  }
}
