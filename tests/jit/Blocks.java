// release: 27
// timeout: 120
// A thread takes 32 methods in one module when it is about to wait and has compiled nothing for five seconds. In each such block are methods that stay and others that are dropped, whose places
// new ones take, over and over: so the blocks a thread has are made anew. After each wait all has to be right, in the thread that made them and in one that only calls.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;
import static java.lang.constant.ConstantDescs.*;

public class Blocks {
  static final int EACH = 160;
  static final class Own extends ClassLoader { Own() { super(Blocks.class.getClassLoader()); } Class<?> of(byte[] b) { return defineClass(null, b, 0, b.length); } }
  public interface One { int ask(int x); }
  static int right(int k, int x) { int v = x * (k | 1) ^ k; for (int n = 0; n < 6; n++) v = v * 31 + n; return v; }
  /** One class with a method of its own each, too large to be copied into a caller. */
  static One[] make(int seed) throws Exception {
    Own own = new Own(); One[] all = new One[EACH];
    for (int i = 0; i < EACH; i++) { int k = seed * EACH + i; ClassDesc self = ClassDesc.of("One" + i);
      byte[] b = ClassFile.of().build(self, c -> { c.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(ClassDesc.of("Blocks$One")).withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, x -> x.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_());
        c.withMethodBody("ask", MethodTypeDesc.of(CD_int, CD_int), ClassFile.ACC_PUBLIC, x -> { x.iload(1).loadConstant(k | 1).imul().loadConstant(k).ixor().istore(1); for (int n = 0; n < 6; n++) x.iload(1).bipush(31).imul().bipush(n).iadd().istore(1); for (int n = 0; n < 12; n++) x.iinc(1, 1).iinc(1, -1); x.iload(1).ireturn(); }); });
      all[i] = (One) own.of(b).getDeclaredConstructor().newInstance(); }
    return all;
  }
  static volatile One[] stay, go; static volatile int seedOfGo;
  static int wrong(int times) { int wrong = 0; for (int i = 0; i < EACH; i++) for (int x = 0; x < times; x++) { if (stay[i].ask(x) != right(i, x)) wrong++; if (go[i].ask(x) != right(seedOfGo * EACH + i, x)) wrong++; } return wrong; }
  public static void main(String[] args) throws Exception {
    stay = make(0); ExecutorService other = Executors.newSingleThreadExecutor(); WeakReference<One> last = null; String gone = "";
    for (int round = 1; round <= 4; round++) {
      go = make(round); seedOfGo = round; int mine = wrong(260), its = other.submit(() -> wrong(260)).get();
      Thread.sleep(5200); // Twice: only so many blocks are taken at one wait.
      for (int i = 0; i < 8; i++) Thread.sleep(3); mine += wrong(50); Future<Integer> f = other.submit(() -> wrong(50)); its += f.get();
      if (last != null) gone += last.refersTo(null) ? " gone" : " there"; System.out.println("round " + round + ": " + mine + " " + its);
      last = new WeakReference<>(go[0]); go = null; for (int i = 0; i < 3; i++) { System.gc(); Thread.sleep(10); }
    }
    other.shutdown(); System.out.println("the old ones:" + gone);
  }
}
