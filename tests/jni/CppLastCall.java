// native: liblastcall.so last.cpp
// C++ whose last call hands on a struct by value, copied from a reference: the callee has to see what the caller copied.
public class CppLastCall {
    static native String copied(int a, int b, int c, int d);
    static native double summed(double x, double y, double z);
    static native String thrice(int n);
    public static void main(String[] args) {
        System.loadLibrary("lastcall");
        for (int i = 1; i < 4; i++) System.out.println(copied(i, i * 10, i * 100, i * 1000));
        System.out.println(summed(0.5, 0.25, 4));
        System.out.println(thrice(7));
    }
}
