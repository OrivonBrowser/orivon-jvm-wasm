// needs: quiet
// Threads start quickly enough that a pool of fifty is no wait: in the program that loads libraries too (run.sh with java-pic.wasm).
public class StartCost {
    public static void main(String[] args) throws Exception {
        long t0 = System.nanoTime();
        for (int i = 0; i < 50; i++) { Thread t = new Thread(() -> {}); t.start(); t.join(); }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println("50 threads within 4 s: " + (ms < 4000));
        System.err.println("50 threads took " + ms + " ms");
    }
}
