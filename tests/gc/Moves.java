// release: 27
// vm: -Xmx64m -Xmn1m -XX:-ResizeTLAB -XX:TLABSize=4k -XX:MinTLABSize=2k
// timeout: 120
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.invoke.*;
import java.util.*;

// Every bytecode at which a collection may move objects, in hot methods that hold objects in locals, among values on the expression stack and in both, before it and
// after it. The young generation is so small that each of them meets hundreds of collections, and what was held has to be the same object after.
public class Moves {
    static final class Box { final int n; Box next; Box(int n) { this.n = n; } }
    static class Wide { long a, b, c, d, e, f, g, h, i, j; Box box; Wide(Box box) { this.box = box; a = box.n; j = a; } }
    static final Object lock = new Object();
    static int sum(Box a, Object made, Box b, int[] c) { return a.n * 31 + b.n * 7 + c[c.length - 1] + (made == null ? 1000 : 0); }
    /** What a stale address leads to looks right until the memory is used again. So the first object of a case is known to the collector here too, and has to be the very same one. */
    static Box known;
    static Box box(int i) { return new Box(i); }
    static Box first(int i) { Box a = new Box(i); known = a; return a; }
    static int same(Box a) { return a == known ? 0 : 1_000_000; }

    static int news(int i) { Box a = first(i), b = new Box(i + 1); int[] c = { i, i * 3 }; return sum(a, new Wide(a), b, c) + a.n + b.n + c[0] + same(a); }
    static int arrays(int i) { Box a = first(i); int[] c = { i }; Box b = box(i + 2); return sum(a, new long[i % 300], b, c) + a.n + sum(b, new byte[i % 2000], a, c) + b.n + same(a); }
    static int objects(int i) { Box a = first(i); int[] c = { i }; Box b = box(i + 2); Box[] all = new Box[i % 200 + 1]; all[i % all.length] = a; return sum(a, new Box[i % 400], b, c) + all[i % all.length].n + b.n + same(a); }
    static int tables(int i) { Box a = first(i); int[] c = { i }; Box b = box(i + 3); int r = same(a) + sum(a, new Box[3][i % 40], b, c) + a.n + b.n; Object[][][] t = new Object[2][3][i % 20 + 1]; t[1][2][0] = b; r += a.n + ((Box) t[1][2][0]).n; return r + c[0] + same(a); }
    static int calls(int i) { Box a = first(i); int[] c = { i }; return sum(a, more(i), box(i + 4), c) + a.n + more(i).length + c[0] + same(a); }
    static byte[] more(int i) { byte[] b = new byte[i % 700 + 500]; b[7] = 1; return b; }
    static int held() { int n = 0; for (int k = 0; k < 40; k++) n += more(200).length; return n; }
    static final Object gate = new Object(); static volatile int asked, held;
    /** The lock is another thread's until a collection was made. */
    static int waits(int i) { Box a = first(i); int[] c = { i }; asked = i; synchronized (gate) { return a.n + c[0] + same(a); } }
    /** The same at the door of a synchronized method, whose frame nobody has looked at yet, below others of that kind. */
    static final class Door { Box b; Door next; Door(Box b, Door next) { this.b = b; this.next = next; } synchronized int in(Box a, int i, int deep, Object c) { return deep == 0 ? a.n + b.n + i + same(a) : next.in(a, i, deep - 1, c) + ((int[]) c)[0]; } }
    static int waitsAtDoor(int i, Door d) { Box a = first(i); asked = i; return d.in(a, i, 3, new int[] { i }) + a.n + same(a); }
    static Object held(int i) { return i % 2 == 0 ? gate : last; }
    static final Door last = new Door(new Box(9), null), front = new Door(new Box(1), new Door(new Box(2), new Door(new Box(3), last)));
    static void holds(int from, int to) { for (int i = from; i < to; i++) { synchronized (held(i)) { held = i; while (asked < i) Thread.onSpinWait(); long end = System.nanoTime() + 200_000; while (System.nanoTime() < end) { } for (int k = 0; k < 2500; k++) more(k); } while (asked == i && held == i && i < to - 1) { if (done == i) break; Thread.onSpinWait(); } } }
    static volatile int done = -1;
    static int locks(int i) { Box a = first(i); int[] c = { i }; synchronized (lock) { Box b = box(i + 5); synchronized (a) { return sum(a, new Wide(b), b, c) + a.n + b.n + same(a); } } }
    static int loops(int i) { Box a = first(i), last = null; int r = 0; for (int k = 0; k < 30; k++) { Box x = new Box(k); x.next = last; last = x; r += a.n + same(a); } while (last != null) { r += last.n; last = last.next; } return r + a.n + same(a); }
    /** Which way it went decides what is known where the ways meet. */
    static int ways(int i) { Box a = first(i), b = a; Object o = null; if (i % 3 == 0) o = new Wide(a); else if (i % 3 == 1) b = new Box(i + 9); int r = a.n + b.n; if (i % 5 == 0) { o = new int[300]; r += b.n; } return r + a.n * 3 + b.n + (o == null ? 1 : 0) + same(a); }
    static int caught(int i) { Box a = box(i); try { Box b = new Box(i); int[] c = new int[i % 100]; return b.n + c[i % 130] + a.n; } catch (ArrayIndexOutOfBoundsException e) { return a.n - 1; } }
    static int text(int i) { Box a = first(i); String s = "a" + i; Object[] p = { a, s, i }; String t = Arrays.toString(new int[] { a.n, s.length() }); return t.length() + ((Box) p[0]).n + a.n + s.hashCode() + ((String) p[1]).length() + same(a); }

    /** A switch is the way into the loop, which needs what the call before it may have moved. */
    static int into(int i) { Box a = first(i), b = box(i + 1); int n = i % 5, r = more(i).length + new long[i % 90].length; switch (i & 3) { default: return a.n; case 0: case 2: } while (n > 0) { r = r * 31 + a.n + b.n + same(a); n--; } return r + same(a); }
    static int back(int i) { Box a = first(i); int k = 0, r = 0; while (true) { r += more(i + k).length + a.n + same(a); k++; switch (k) { case 1: case 2: case 4: continue; case 3: r ^= a.n; continue; default: return r + a.n + same(a); } } }
    /** Values below a condition, of which each way takes some. */
    static int below(int i) { Box a = first(i); return a.n + new Box(i + 2).n * (i % 2 == 0 ? more(i).length : a.n) + sum(new Box(i), i % 3 == 0 ? more(i) : null, i % 5 == 0 ? new Box(3) : a, new int[] { more(i).length }) + a.n + same(a); }

    /** An object that has to be told to the finalizer is always the machine's to make. */
    static class Ends { static int ended; final byte[] body = new byte[900]; int n = 6; protected void finalize() { ended++; } }
    static int ending(int i) { if (i % 8 != 0) return i; Box a = first(i), b = box(i + 1); int[] c = { i }; return sum(a, new Ends(), b, c) + a.n + b.n + same(a); }

    /** A loop whose way back is no jump: the block behind the condition is its head. An object waits on the expression stack all the while. */
    static MethodHandle fallsBack() throws Exception {
        ClassDesc box = ClassDesc.of("Moves$Box"); MethodTypeDesc type = MethodTypeDesc.of(box, box, ConstantDescs.CD_int);
        byte[] b = ClassFile.of().build(ClassDesc.of("Falls"), c -> c.withMethodBody("back", type, ClassFile.ACC_PUBLIC | ClassFile.ACC_STATIC, x -> {
            Label head = x.newLabel(), body = x.newLabel(), out = x.newLabel();
            x.aload(0).goto_(head).labelBinding(body).iinc(1, -1).iload(1).ifeq(out).labelBinding(head).iload(1).iconst_1().iadd().istore(1).iinc(1, -1).goto_(body).labelBinding(out).areturn(); }));
        return MethodHandles.lookup().findStatic(MethodHandles.lookup().defineClass(b), "back", MethodType.methodType(Box.class, Box.class, int.class));
    }

    interface Case { int ask(int i); }
    static void run(String name, Case c) { long r = 0; for (int i = 0; i < 40000; i++) r = r * 31 + c.ask(i); System.out.println(name + " " + r); }
    public static void main(String[] args) throws Throwable {
        // One that waits for the lock makes taking it a matter for the machine, where a collection may come as well.
        boolean[] over = new boolean[1]; Thread t = new Thread(() -> { Box a = box(5); while (true) { synchronized (lock) { if (over[0]) return; if (new Wide(a).box != a || a.n != 5 || held() != 40 * 700) System.out.println("not the same"); } Thread.onSpinWait(); } }); t.start();
        run("locks held by two", Moves::locks); synchronized (lock) { over[0] = true; } t.join();
        run("news", Moves::news); run("ending", Moves::ending);
        int r = 0; for (int i = -3000; i < 0; i++) r = r * 31 + waits(i) + waitsAtDoor(i, front); asked = 0; Thread holder = new Thread(() -> holds(1, 200)); holder.start();
        for (int i = 1; i < 200; i++) { while (held != i) Thread.onSpinWait(); r = r * 31 + (i % 2 == 0 ? waits(i) : waitsAtDoor(i, front)); done = i; } holder.join(); System.out.println("waits " + r);
        MethodHandle back = fallsBack(); boolean[] enough = new boolean[1]; Thread busy = new Thread(() -> { byte[] b = null; while (!enough[0]) { b = new byte[2000]; Thread.onSpinWait(); synchronized (enough) { } } }); busy.start();
        int wrong = 0; for (int i = 0; i < 700; i++) { Box a = first(i); if ((Box) back.invokeExact(a, i < 400 ? 50 : 300_000) != known) wrong++; } synchronized (enough) { enough[0] = true; } busy.join(); System.out.println("falls back " + wrong); run("into", Moves::into); run("back", Moves::back); run("below", Moves::below); run("arrays", Moves::arrays); run("objects", Moves::objects); run("tables", Moves::tables); run("calls", Moves::calls); run("locks", Moves::locks); run("loops", Moves::loops); run("ways", Moves::ways); run("caught", Moves::caught); run("text", Moves::text);
    }
}
