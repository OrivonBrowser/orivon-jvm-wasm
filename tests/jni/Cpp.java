// native: libcpplib.so cpplib.cpp
/** A library in C++: constructors run at load, exceptions, the standard library, threads and thread-local storage. */
public class Cpp {
    static native String words(String text);
    static native String thrown(int depth);
    static native int parallel(int threads, int each);
    static native int constructed();

    public static void main(String[] args) throws Exception {
        System.loadLibrary("cpplib");
        System.out.println("constructed " + constructed());
        System.out.println(words("b c a b c b"));
        System.out.println(thrown(5));
        System.out.println("parallel " + parallel(4, 10000));
        Thread[] t = new Thread[4];
        String[] out = new String[4];
        for (int i = 0; i < 4; i++) { int n = i; t[i] = new Thread(() -> out[n] = thrown(n)); t[i].start(); }
        for (int i = 0; i < 4; i++) { t[i].join(); System.out.println(out[i]); }
    }
}
