// Functions of the C library, found by name in the linker's default lookup and called, with no library of the program's own.
// release: 25
import java.lang.foreign.*;
import java.lang.invoke.*;
import static java.lang.foreign.ValueLayout.*;

public class Names {
    static final Linker L = Linker.nativeLinker();
    static final AddressLayout TEXT = ADDRESS.withTargetLayout(MemoryLayout.sequenceLayout(4096, JAVA_BYTE));
    // size_t and long have the computer's own size: the call takes them as the linker says.
    static final MemoryLayout SIZE = L.canonicalLayouts().get("size_t");
    static Object call(String name, FunctionDescriptor d, Object... args) throws Throwable {
        Object[] given = args.clone();
        for (int i = 0; i < given.length; i++) if (d.argumentLayouts().get(i) instanceof OfInt && given[i] instanceof Long n) given[i] = n.intValue();
        return L.downcallHandle(L.defaultLookup().find(name).orElseThrow(() -> new AssertionError(name + " is not found")), d).invokeWithArguments(given);
    }
    public static void main(String[] args) throws Throwable {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment s = a.allocateFrom("orivon, java"), buf = a.allocate(256);
            System.out.println("strlen " + ((Number) call("strlen", FunctionDescriptor.of(SIZE, ADDRESS), s)).longValue());
            System.out.println("toupper " + call("toupper", FunctionDescriptor.of(JAVA_INT, JAVA_INT), (int) 'j'));
            System.out.println("strtol " + call("strtoll", FunctionDescriptor.of(JAVA_LONG, ADDRESS, ADDRESS, JAVA_INT), a.allocateFrom("-7fz"), MemorySegment.NULL, 16));
            System.out.println("strchr " + (((MemorySegment) call("strchr", FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT), s, (int) ',')).address() - s.address()));
            System.out.println("memcmp " + call("memcmp", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, SIZE), s, s, 12L));
            System.out.println("fnmatch " + call("fnmatch", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, JAVA_INT), a.allocateFrom("*.ja[rv]"), a.allocateFrom("app.jar"), 0));
            System.out.println("basename " + ((MemorySegment) call("basename", FunctionDescriptor.of(TEXT, ADDRESS), a.allocateFrom("/usr/lib/jvm"))).getString(0));
            System.out.println("pow " + call("pow", FunctionDescriptor.of(JAVA_DOUBLE, JAVA_DOUBLE, JAVA_DOUBLE), 2.0, 0.5));
            System.out.println("getpid " + ((int) call("getpid", FunctionDescriptor.of(JAVA_INT)) == ProcessHandle.current().pid()));
            System.out.println("snprintf " + L.downcallHandle(L.defaultLookup().find("snprintf").orElseThrow(), FunctionDescriptor.of(JAVA_INT, ADDRESS, SIZE, ADDRESS, JAVA_INT, JAVA_DOUBLE), Linker.Option.firstVariadicArg(3))
                .invokeWithArguments(buf, SIZE instanceof OfInt ? (Object) 256 : (Object) 256L, a.allocateFrom("%d %.2f"), 7, 2.5) + " " + buf.getString(0));
        }
        System.out.println("nothing " + L.defaultLookup().find("no_such_function_here").isPresent());
    }
}
