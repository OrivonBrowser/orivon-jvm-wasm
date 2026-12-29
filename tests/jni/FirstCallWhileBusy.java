// native: libfirstcall.so firstcall.c
// timeout: 30

/** A native method is called for the first time while another thread computes and never waits. */
public class FirstCallWhileBusy {
  static native int first(int x);
  static native int second(int x);
  static volatile boolean stop, busy;

  public static void main(String[] args) throws Exception {
    System.loadLibrary("firstcall");
    System.out.println("nobody busy " + first(1));
    Thread t = new Thread(() -> { busy = true; int i = 0; while (!stop) i++; });
    t.start(); while (!busy) Thread.sleep(1);
    Thread.sleep(300);
    System.out.println("called before " + first(2));
    System.out.println("never called " + second(3));
    stop = true; t.join(); System.out.println("ended");
  }
}
