// Streams of C++ go on working in a library after their first use.
// native: libstream.so stream.cpp
public class CppStream {
    static native String text(int n);
    public static void main(String[] args) {
        System.loadLibrary("stream");
        for (int i = 1; i <= 4; i++) System.out.println("[" + text(i) + "]");
    }
}
