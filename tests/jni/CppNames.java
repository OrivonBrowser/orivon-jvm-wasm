// A library's classes named as some of the virtual machine's keep their own functions.
// native: libnames.so names.cpp
public class CppNames {
    static native String all();
    public static void main(String[] args) {
        System.loadLibrary("names");
        System.out.println(all());
    }
}
