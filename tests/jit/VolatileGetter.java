// release: 27
// timeout: 120
// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:WasmJITCallThreshold=20 -XX:WasmJITLoopThreshold=60
// A getter of a volatile field, small enough to go into its caller, keeps the order of a volatile read there: who sees the new flag sees what was written before it. Only a
// processor that reorders loads can show otherwise, so on x86 this passes whatever the compiler does; on ARM it is the test.
public class VolatileGetter {
  static final class Box { volatile int flag; int flag() { return flag; } }
  static final class Data { int value; }
  static final int ROUNDS = 200_000;
  static int read(Box b) { return b.flag(); }
  public static void main(String[] args) throws Exception {
    Box box = new Box(), back = new Box(); Data[] data = new Data[64]; for (int i = 0; i < data.length; i++) data[i] = new Data();
    int[] late = new int[1];
    Thread reader = new Thread(() -> {
      for (int n = 1; n <= ROUNDS; n++) {
        while (read(box) < n) Thread.onSpinWait();
        for (Data d : data) if (d.value < n) late[0]++;
        back.flag = n;
      }
    });
    reader.start();
    for (int n = 1; n <= ROUNDS; n++) { for (int i = data.length - 1; i >= 0; i--) data[i].value = n; box.flag = n; while (read(back) < n) Thread.onSpinWait(); }
    reader.join();
    System.out.println("late " + late[0]);
  }
}
