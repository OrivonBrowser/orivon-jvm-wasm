// Natives that throw, that call Java that throws, a thousand deep between C and Java, synchronized natives, missing ones.
// native: libdeep.so deep.c
// release: 21
// vm: -Xss4m
public class JniDeep {
    static native int down(int n);
    static native int downThrow(int n);
    static native long downArgs(int n, long a, double b, float c, Object o);
    static native void throwIt(String kind, String why);
    static native void callThrower();
    static native void callAndSwallow();
    static native void leave(Runnable r);
    static synchronized native int held(Object cls);
    synchronized native int heldHere();
    static synchronized native void waitAndCall(Runnable r);
    static synchronized native void throwHeld();
    static native void missing();
    native int missing(int a, long b, String c);
    static native void missing_under_score(int[] a);
    static class In_ner { static native void not_there(String[][] a, double d); }
    static native Object nil(Object o);

    static int javaDown(int n) { return n == 0 ? 0 : down(n - 1) + 1; }
    static int javaDownThrow(int n) { if (n == 0) throw new IllegalStateException("bottom"); return downThrow(n - 1) + 1; }
    static long javaDownArgs(int n, long a, double b, float c, Object o) {
        return n == 0 ? a + (long) b + (long) c + o.hashCode() : downArgs(n - 1, a * 3 + n, b + 0.5, c + 1, o) + 1;
    }
    static void thrower() { throw new UnsupportedOperationException("from the thrower"); }
    static void show(Runnable r) {
        try { r.run(); System.out.println("returned"); }
        catch (Throwable t) {
            System.out.println(t.getClass().getName() + ": " + String.valueOf(t.getMessage()).replaceFirst("java.library.path: .*", "java.library.path"));
        }
    }
    public static void main(String[] args) throws Exception {
        System.loadLibrary("deep");
        for (int n : new int[] {1, 10, 100, 1000}) System.out.println("down " + n + " " + javaDown(n) + " " + down(n));
        for (int r = 0; r < 3000; r++) if (javaDown(20) != 20 || downArgs(10, r, 1, 2, "s") != downArgs(10, r, 1, 2, "s")) throw new AssertionError();
        System.out.println("down hot " + javaDown(1000) + " " + downArgs(1000, 1, 2.5, 3, "seed"));
        for (int n : new int[] {1, 100, 1000}) {
            int m = n;
            show(() -> javaDownThrow(m));
        }
        for (int r = 0; r < 2000; r++) try { javaDownThrow(10); } catch (IllegalStateException e) { if (!e.getMessage().equals("bottom")) throw e; }
        System.out.println("threw hot");
        String deepest = "";
        try { javaDownThrow(100); } catch (IllegalStateException e) { StackTraceElement[] s = e.getStackTrace(); deepest = s.length + " " + s[0].getMethodName() + " " + s[1].getMethodName() + " " + s[2].getMethodName(); }
        System.out.println("trace " + deepest);
        // A recursion with no end, through C: an error that can be caught, and the program goes on.
        for (int r = 0; r < 2; r++) {
            try { down(Integer.MAX_VALUE); System.out.println("no overflow"); }
            catch (StackOverflowError e) { System.out.println("StackOverflowError"); }
            System.out.println("after " + down(50));
        }
        for (int r = 0; r < 20000; r++) {
            try { throwIt("java/lang/IllegalArgumentException", "w" + r); throw new AssertionError(); }
            catch (IllegalArgumentException e) { if (!e.getMessage().equals("w" + r)) throw e; }
        }
        show(() -> throwIt("java/lang/Error", "an error"));
        show(() -> throwIt("java/io/IOException", "checked, from a method that declares none"));
        for (int r = 0; r < 3; r++) show(JniDeep::callThrower);
        for (int r = 0; r < 20000; r++) callAndSwallow();
        System.out.println("swallowed");
        show(() -> leave(JniDeep::thrower));
        show(() -> leave(() -> { Object o = null; o.hashCode(); }));
        show(() -> leave(() -> { int[] a = new int[2]; a[args.length + 2] = 1; }));
        System.out.println("held " + held(JniDeep.class) + " " + new JniDeep().heldHere());
        long sum = 0;
        for (int r = 0; r < 100000; r++) sum += held(JniDeep.class) + new JniDeep().heldHere();
        System.out.println("held hot " + sum);
        for (int r = 0; r < 500; r++) try { throwHeld(); } catch (RuntimeException e) {}
        System.out.println("holds after throw " + Thread.holdsLock(JniDeep.class));
        Thread other = new Thread(() -> { synchronized (JniDeep.class) { System.out.println("other got the lock"); } });
        waitAndCall(() -> {
            other.start();
            for (int i = 0; i < 500 && other.getState() != Thread.State.BLOCKED; i++) try { Thread.sleep(20); } catch (InterruptedException e) {}
            System.out.println("still inside, " + other.getState());
        });
        other.join();
        show(JniDeep::missing);
        show(() -> new JniDeep().missing(1, 2, "3"));
        show(() -> missing_under_score(null));
        show(() -> In_ner.not_there(null, 0));
        for (int r = 0; r < 1000; r++) try { missing(); } catch (UnsatisfiedLinkError e) { if (e.getMessage() == null) throw e; }
        System.out.println("missing hot");
        show(() -> System.loadLibrary("nothinghere"));
        show(() -> System.load("relative/path.so"));
        show(() -> System.load("/no/such/file.so"));
        System.out.println(System.mapLibraryName("foo"));
        int nulls = 0;
        for (int r = 0; r < 100000; r++) if (nil(r % 3 == 0 ? null : "x") == null) nulls++;
        System.out.println("nulls " + nulls);
    }
}
