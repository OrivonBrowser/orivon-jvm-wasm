import java.util.*;
import java.util.concurrent.*;
import java.util.stream.*;

public class ForkJoinAndFutures {
  static class Fib extends RecursiveTask<Long> { final int n; Fib(int n) { this.n = n; }
    protected Long compute() { if (n < 14) return slow(n); Fib a = new Fib(n - 1); a.fork(); return new Fib(n - 2).compute() + a.join(); }
    static long slow(int n) { return n < 2 ? n : slow(n - 1) + slow(n - 2); } }
  public static void main(String[] args) throws Exception {
    System.out.println(ForkJoinPool.commonPool().invoke(new Fib(27)));
    CompletableFuture<String> a = CompletableFuture.supplyAsync(() -> "a"), b = CompletableFuture.supplyAsync(() -> "b");
    System.out.println(a.thenCombine(b, String::concat).thenApplyAsync(x -> x + "!").get(20, TimeUnit.SECONDS));
    CompletableFuture<Object> bad = CompletableFuture.supplyAsync(() -> { throw new RuntimeException("x"); });
    System.out.println(bad.exceptionally(e -> "recovered " + e.getCause().getMessage()).join());
    CompletableFuture.allOf(IntStream.range(0, 50).mapToObj(i -> CompletableFuture.runAsync(() -> {})).toArray(CompletableFuture[]::new)).join();
    System.out.println("all done");
    try { new CompletableFuture<>().orTimeout(80, TimeUnit.MILLISECONDS).join(); } catch (CompletionException e) { System.out.println(e.getCause().getClass().getSimpleName()); }
    System.out.println(new CompletableFuture<String>().completeOnTimeout("default", 80, TimeUnit.MILLISECONDS).join());
    System.out.println(IntStream.range(0, 200000).parallel().filter(i -> BigInteger_isPrime(i)).count());
    ConcurrentHashMap<Integer, Integer> m = new ConcurrentHashMap<>(); IntStream.range(0, 100000).parallel().forEach(i -> m.merge(i % 100, 1, Integer::sum));
    System.out.println(m.size() + " " + m.values().stream().mapToInt(i -> i).sum() + " " + m.reduceValuesToInt(1, i -> i, 0, Integer::sum));
    SubmissionPublisher<Integer> pub = new SubmissionPublisher<>(); CompletableFuture<Void> end = pub.consume(x -> System.out.print(x + " ")); pub.submit(1); pub.submit(2); pub.close(); end.get(20, TimeUnit.SECONDS); System.out.println();
  }
  static boolean BigInteger_isPrime(int i) { if (i < 2) return false; for (int k = 2; k * k <= i; k++) if (i % k == 0) return false; return true; }
}
