import java.lang.ref.*;
import java.util.*;

public class References {
  static void collect(java.util.function.BooleanSupplier done) throws InterruptedException { for (int i = 0; i < 200 && !done.getAsBoolean(); i++) { System.gc(); Thread.sleep(10); } }
  public static void main(String[] args) throws Exception {
    Object strong = new Object(); WeakReference<Object> ws = new WeakReference<>(strong);
    ReferenceQueue<Object> q = new ReferenceQueue<>(); WeakReference<Object> w = new WeakReference<>(new byte[1000], q);
    PhantomReference<Object> p = new PhantomReference<>(new int[10], q); SoftReference<Object> s = new SoftReference<>(new int[10]);
    collect(() -> w.get() == null);
    System.out.println("weak cleared " + (w.get() == null)); System.out.println("strong kept " + (ws.get() == strong)); System.out.println("soft kept " + (s.get() != null));
    Set<Reference<?>> got = new HashSet<>(); for (int i = 0; i < 2; i++) { Reference<?> r = q.remove(5000); if (r != null) got.add(r); System.gc(); }
    System.out.println("queued " + got.contains(w) + " " + got.contains(p) + " " + p.get());
    WeakHashMap<Object, String> m = new WeakHashMap<>(); Object key = new Object(); m.put(key, "a"); m.put(new Object(), "b"); collect(() -> m.size() == 1); System.out.println(m.size() + " " + m.get(key));
    Reference.reachabilityFence(strong);
  }
}
