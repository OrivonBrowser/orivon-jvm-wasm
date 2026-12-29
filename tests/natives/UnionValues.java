// Unions passed and returned by value through java.lang.foreign: from Java to a function that is Java again, so both ways of each.
// release: 27
// vm: --enable-native-access=ALL-UNNAMED
import java.lang.foreign.*;
import java.lang.invoke.*;
import java.util.*;
import static java.lang.foreign.ValueLayout.*;

public class UnionValues {
  static MemorySegment flip(MemorySegment in) {
    MemorySegment out = Arena.global().allocate(in.byteSize(), 16);
    for (long i = 0; i < in.byteSize(); i++) out.set(JAVA_BYTE, i, (byte) ~in.get(JAVA_BYTE, i));
    return out;
  }
  static int mixed(int a, MemorySegment in, double d, MemorySegment second) { int s = a; for (long i = 0; i < in.byteSize(); i++) s = s * 31 + in.get(JAVA_BYTE, i); return s * 31 + (int) d + second.get(JAVA_BYTE, 0); }
  static String hex(MemorySegment m) { return HexFormat.of().formatHex(m.toArray(JAVA_BYTE)); }
  public static void main(String[] args) throws Throwable {
    Linker linker = Linker.nativeLinker(); MethodHandles.Lookup l = MethodHandles.lookup();
    Map<String, GroupLayout> all = new LinkedHashMap<>();
    all.put("int or float", MemoryLayout.unionLayout(JAVA_INT, JAVA_FLOAT));
    all.put("byte or boolean", MemoryLayout.unionLayout(JAVA_BYTE, JAVA_BOOLEAN));
    all.put("short or char", MemoryLayout.unionLayout(JAVA_SHORT, JAVA_CHAR));
    all.put("long or double", MemoryLayout.unionLayout(JAVA_LONG, JAVA_DOUBLE));
    all.put("int or double", MemoryLayout.unionLayout(JAVA_INT, JAVA_DOUBLE));
    all.put("one int", MemoryLayout.unionLayout(JAVA_INT));
    all.put("one double", MemoryLayout.unionLayout(JAVA_DOUBLE));
    all.put("bytes or a long", MemoryLayout.unionLayout(MemoryLayout.sequenceLayout(24, JAVA_BYTE), JAVA_LONG));
    all.put("a struct or an int", MemoryLayout.unionLayout(MemoryLayout.structLayout(JAVA_INT, JAVA_FLOAT, JAVA_LONG), JAVA_INT));
    all.put("a union in a struct", MemoryLayout.structLayout(JAVA_INT, MemoryLayout.unionLayout(JAVA_INT, JAVA_FLOAT), JAVA_LONG));
    all.put("a union alone in a struct", MemoryLayout.structLayout(MemoryLayout.unionLayout(JAVA_LONG, JAVA_DOUBLE)));
    all.put("unions in a row", MemoryLayout.structLayout(MemoryLayout.sequenceLayout(3, MemoryLayout.unionLayout(JAVA_INT, JAVA_FLOAT)), JAVA_INT));
    try (Arena a = Arena.ofConfined()) {
      for (var e : all.entrySet()) {
        GroupLayout u = e.getValue(); MemorySegment in = a.allocate(u);
        for (long i = 0; i < in.byteSize(); i++) in.set(JAVA_BYTE, i, (byte) (i * 7 + 1));
        FunctionDescriptor f = FunctionDescriptor.of(u, u), g = FunctionDescriptor.of(JAVA_INT, JAVA_INT, u, JAVA_DOUBLE, u);
        MemorySegment flip = linker.upcallStub(l.findStatic(UnionValues.class, "flip", f.toMethodType()), f, a), mixed = linker.upcallStub(l.findStatic(UnionValues.class, "mixed", g.toMethodType()), g, a);
        MemorySegment out = (MemorySegment) linker.downcallHandle(flip, f).invoke((SegmentAllocator) a, in);
        int s = (int) linker.downcallHandle(mixed, g).invoke(7, in, 2.5, in);
        System.out.println(e.getKey() + ": " + u.byteSize() + " bytes, " + hex(in) + " " + hex(out) + " " + s);
      }
    }
  }
}
