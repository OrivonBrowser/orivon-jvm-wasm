// The invocation interface: threads that C makes attach, call Java and detach, as daemons or not; JNI_OnLoad, JNI_OnUnload when the
// loader of the library is collected, GetEnv, and a library shared by name between two loaders.
// native: libthreads.so threads.c
// native: libunload.so unload.c
// release: 21
import java.lang.ref.*;
import java.net.*;
import java.nio.file.*;
import java.util.concurrent.atomic.*;

public class JniThreads {
    static native void onLoadSaid();
    static native String start(int threads, int rounds, boolean daemon);
    static native void leaveRunning(boolean daemon);
    static native String attachArgs(String name);
    static native void noDetach();
    static native long stress(int rounds);
    static final AtomicInteger calls = new AtomicInteger();
    static void seen(int n) {
        calls.addAndGet(n);
        Thread t = Thread.currentThread();
        if (n == 0) System.out.println("in " + t.getName() + " daemon " + t.isDaemon() + " group " + t.getThreadGroup().getName() + " loader " + (t.getContextClassLoader() != null));
    }
    public static class Unload {
        static { System.loadLibrary("unload"); }
        public static native int ping();
        public static void main(String[] a) {}
    }
    static class Own extends ClassLoader {
        Own() { super(ClassLoader.getPlatformClassLoader()); }
        @Override protected Class<?> findClass(String n) throws ClassNotFoundException {
            try {
                byte[] b = JniThreads.class.getResourceAsStream(n.replace('.', '/') + ".class").readAllBytes();
                return defineClass(n, b, 0, b.length);
            } catch (Exception e) { throw new ClassNotFoundException(n, e); }
        }
    }
    static WeakReference<ClassLoader> load(boolean tryTwice) throws Exception {
        Own a = new Own();
        Class<?> c = Class.forName("JniThreads$Unload", true, a);
        System.out.println("ping " + c.getMethod("ping").invoke(null));
        if (tryTwice) {
            try { Class.forName("JniThreads$Unload", true, new Own()).getMethod("ping").invoke(null); System.out.println("loaded twice"); }
            catch (ExceptionInInitializerError | java.lang.reflect.InvocationTargetException e) { System.out.println("second loader: " + e.getCause().getClass().getName() + " " + e.getCause().getMessage().contains("already loaded in another classloader")); }
            catch (UnsatisfiedLinkError e) { System.out.println("second loader: UnsatisfiedLinkError " + e.getMessage().contains("already loaded in another classloader")); }
        }
        return new WeakReference<>(a);
    }
    public static void main(String[] args) throws Exception {
        System.loadLibrary("threads");
        System.loadLibrary("threads");
        onLoadSaid();
        for (boolean daemon : new boolean[] {false, true}) {
            System.out.println(start(1, 1, daemon) + " calls " + calls.getAndSet(0));
            System.out.println(start(8, 2000, daemon) + " calls " + calls.getAndSet(0));
            for (int i = 0; i < 40; i++) start(3, 5, daemon);
            System.out.println("many times over, calls " + calls.getAndSet(0));
        }
        System.out.println(attachArgs("named by C"));
        noDetach();
        System.out.println("stress " + stress(100000));
        for (int cycle = 0; cycle < 3; cycle++) {
            WeakReference<ClassLoader> w = load(cycle == 0);
            for (int i = 0; i < 100 && w.get() != null; i++) { System.gc(); Thread.sleep(20); }
            Thread.sleep(300);
            System.out.println("loader collected " + (w.get() == null));
        }
        leaveRunning(true);
        leaveRunning(false);
        System.out.println("main ends");
    }
}
