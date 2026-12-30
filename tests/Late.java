// How late a thread that sleeps wakes on this machine, by desktop Java, in microseconds: what 9 of 10 sleeps stay under. A Mac that saves
// power puts waits together, and one of 20 ms takes 100 there, in a C program too; run.sh tells it to what measures time, as -Dmachine.late.
public class Late {
  public static void main(String[] args) throws Exception {
    long worst = 0;
    for (int ms : new int[] {5, 20, 100}) {
      long[] late = new long[ms == 100 ? 10 : 30];
      for (int i = 0; i < late.length; i++) { long b = System.nanoTime(); Thread.sleep(ms); late[i] = (System.nanoTime() - b) / 1000 - ms * 1000; }
      java.util.Arrays.sort(late); worst = Math.max(worst, late[late.length * 9 / 10]);
    }
    System.out.println(worst);
  }
}
