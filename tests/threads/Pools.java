import java.util.*;
import java.util.concurrent.*;

public class Pools {
  public static void main(String[] args) throws Exception {
    ExecutorService es = Executors.newFixedThreadPool(4);
    List<Callable<Integer>> jobs = new ArrayList<>();
    for (int i = 0; i < 100; i++) { int v = i; jobs.add(() -> v * v); }
    int sum = 0; for (Future<Integer> f : es.invokeAll(jobs)) sum += f.get(); System.out.println(sum);
    System.out.println(es.invokeAny(List.<Callable<String>>of(() -> { throw new Exception("no"); }, () -> "yes")));
    try { es.submit(() -> { throw new IllegalStateException("inside"); }).get(); } catch (ExecutionException e) { System.out.println(e.getCause()); }
    Future<?> slow = es.submit(() -> { try { Thread.sleep(60000); } catch (InterruptedException e) { System.out.println("interrupted"); } });
    try { slow.get(100, TimeUnit.MILLISECONDS); } catch (TimeoutException e) { System.out.println("timeout"); }
    slow.cancel(true); es.shutdown(); System.out.println(es.awaitTermination(20, TimeUnit.SECONDS));
    try { es.submit(() -> 1); } catch (RejectedExecutionException e) { System.out.println("rejected"); }
    ScheduledExecutorService s = Executors.newScheduledThreadPool(2);
    CountDownLatch ticks = new CountDownLatch(5); ScheduledFuture<?> rate = s.scheduleAtFixedRate(ticks::countDown, 0, 20, TimeUnit.MILLISECONDS);
    System.out.println(ticks.await(20, TimeUnit.SECONDS)); rate.cancel(false);
    System.out.println(s.schedule(() -> "later", 50, TimeUnit.MILLISECONDS).get());
    s.shutdownNow();
    ThreadPoolExecutor tp = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(1), new ThreadPoolExecutor.CallerRunsPolicy());
    CountDownLatch hold = new CountDownLatch(1); tp.execute(() -> { try { hold.await(); } catch (InterruptedException e) {} }); tp.execute(() -> {});
    Thread me = Thread.currentThread(); tp.execute(() -> System.out.println("on caller " + (Thread.currentThread() == me))); hold.countDown(); tp.shutdown();
  }
}
