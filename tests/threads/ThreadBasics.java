public class ThreadBasics {
  static final ThreadLocal<Integer> local = ThreadLocal.withInitial(() -> 1);
  static final InheritableThreadLocal<String> inherited = new InheritableThreadLocal<>();
  public static void main(String[] args) throws Exception {
    local.set(10); inherited.set("parent");
    Thread t = new Thread(() -> System.out.println(Thread.currentThread().getName() + " " + local.get() + " " + inherited.get()), "worker"); t.start(); t.join();
    System.out.println(local.get() + " " + Thread.currentThread().getName());
    ThreadGroup g = new ThreadGroup("grp"); Thread d = new Thread(g, () -> {}); System.out.println(d.getThreadGroup().getName() + " " + d.getState() + " " + d.isDaemon());
    Thread u = new Thread(() -> { throw new RuntimeException("loose"); }, "u"); u.setUncaughtExceptionHandler((th, e) -> System.out.println("uncaught in " + th.getName() + " " + e.getMessage())); u.start(); u.join();
    Thread forever = new Thread(() -> { while (true) try { Thread.sleep(1000); } catch (InterruptedException e) {} }); forever.setDaemon(true); forever.start(); System.out.println(forever.isAlive());
    d.start(); d.join(); try { d.start(); } catch (IllegalThreadStateException e) { System.out.println("cannot restart"); }
    System.out.println(Runtime.getRuntime().availableProcessors() >= 1);
    long b = System.currentTimeMillis(); Thread.sleep(150); System.out.println(System.currentTimeMillis() - b >= 140);
    Thread.yield(); Thread.onSpinWait();
    System.out.println("end of main");
  }
}
