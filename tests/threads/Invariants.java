// release: 21
// timeout: 180
// args: 150 2 8 64
// Every kind of lock, queue, pool and meeting point of java.util.concurrent, hammered for so many milliseconds by each of these numbers of
// threads; what must hold at the end is checked. `Invariants 60000 2 8 64` is the long run; a third word like `/Queue/` picks cases.
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.concurrent.locks.*;
import java.util.function.*;
import java.util.stream.*;

public class Invariants {
  static volatile boolean stop;
  static long millis;
  static final Queue<String> wrong = new ConcurrentLinkedQueue<>();
  interface Work { void run(int me) throws Exception; }
  static void check(boolean ok, String what) { if (!ok && wrong.size() < 5) wrong.add(what); }

  /** Runs the work in n threads until the time is over; one that hangs is named with where it stands. */
  static void hammer(int n, Work w) throws Exception {
    stop = false; CyclicBarrier start = new CyclicBarrier(n + 1); Thread[] t = new Thread[n];
    for (int i = 0; i < n; i++) { int me = i; t[i] = new Thread(() -> { try { start.await(); w.run(me); } catch (Throwable e) { check(false, "" + e + Arrays.stream(e.getStackTrace()).limit(3).toList()); stop = true; } }, "w" + i); t[i].start(); }
    start.await(); Thread.sleep(millis); stop = true;
    long end = System.nanoTime() + 60_000_000_000L;
    for (Thread x : t) { x.join(Math.max(1, (end - System.nanoTime()) / 1_000_000)); if (x.isAlive()) { check(false, "hangs: " + Arrays.toString(x.getStackTrace())); x.setDaemon(false); } }
  }

  static final class Shared { long a, b; void step() { a++; b++; if (a != b) check(false, "torn " + a + " " + b); } }
  static void exclusive(int n, Runnable lock, Runnable unlock) throws Exception {
    Shared s = new Shared(); LongAdder all = new LongAdder();
    hammer(n, me -> { long mine = 0; while (!stop) { lock.run(); try { s.step(); } finally { unlock.run(); } mine++; } all.add(mine); });
    check(s.a == all.sum(), "counted " + s.a + " of " + all.sum());
  }
  static void readers(int n, Lock r, Lock w) throws Exception {
    Shared s = new Shared(); AtomicInteger in = new AtomicInteger(); LongAdder writes = new LongAdder();
    hammer(n, me -> { int k = me; while (!stop) if (k++ % 8 == 0) { w.lock(); try { check(in.get() == 0, "a reader beside the writer"); s.step(); writes.increment(); } finally { w.unlock(); } }
      else { r.lock(); try { in.incrementAndGet(); if (s.a != s.b) check(false, "read torn"); in.decrementAndGet(); } finally { r.unlock(); } } });
    check(s.a == writes.sum(), "writes " + s.a + " of " + writes.sum());
  }
  /** Half give numbers, half take them: each arrives once, and those of one giver in order where one taker sees them. */
  static void queue(int n, boolean ordered, BlockingQueue<long[]> q) throws Exception {
    int givers = Math.max(1, n / 2); AtomicInteger giving = new AtomicInteger(givers); LongAdder gave = new LongAdder(), sum = new LongAdder(), got = new LongAdder(), took = new LongAdder();
    hammer(givers * 2, me -> {
      if (me < givers) { try { for (long i = 1; !stop; i++) { long[] x = {me, i, ~i}; if (i % 7 == 0) { while (!q.offer(x, 10, TimeUnit.MILLISECONDS)); } else q.put(x); gave.increment(); sum.add(i * 31 + me); } } finally { giving.decrementAndGet(); } }
      else { long[] last = new long[givers]; while (true) { boolean over = giving.get() == 0; long[] x = took.sum() % 5 == 0 ? q.poll() : q.poll(5, TimeUnit.MILLISECONDS); if (x == null) { if (over) break; continue; }
        check(x[2] == ~x[1], "half an item"); int g = (int) x[0]; if (ordered) check(x[1] > last[g], "out of order " + last[g] + " then " + x[1]); last[g] = x[1]; took.increment(); got.add(x[1] * 31 + x[0]); } } });
    check(gave.sum() == took.sum() && sum.sum() == got.sum(), "gave " + gave.sum() + " took " + took.sum()); check(q.isEmpty(), "left " + q.size());
  }
  static void bag(int n, Consumer<Long> add, Supplier<Long> take) throws Exception {
    LongAdder in = new LongAdder(), out = new LongAdder();
    hammer(n, me -> { for (long i = 1; !stop; i++) { add.accept(i * 1000 + me); in.add(i * 1000 + me); Long x = take.get(); if (x != null) out.add(x); } });
    for (Long x; (x = take.get()) != null; ) out.add(x); check(in.sum() == out.sum(), "in " + in.sum() + " out " + out.sum());
  }
  static void map(int n, ConcurrentMap<Integer, Long> m) throws Exception {
    LongAdder all = new LongAdder();
    hammer(n, me -> { SplittableRandom r = new SplittableRandom(me); while (!stop) { int k = r.nextInt(100); switch (r.nextInt(5)) {
      case 0 -> { m.merge(k, 1L, Long::sum); all.increment(); } case 1 -> { m.compute(k, (a, b) -> b == null ? 1 : b + 1); all.increment(); }
      case 2 -> { Long old = m.remove(k); if (old != null) all.add(-old); } case 3 -> { Long old = m.putIfAbsent(k, 1L); if (old == null) all.increment(); }
      default -> { Long old = m.get(k); if (old != null && m.replace(k, old, old + 1)) all.increment(); } }
      if (r.nextInt(1000) == 0) m.put(1000 + r.nextInt(5000), 0L); if (r.nextInt(5000) == 0) for (var e : m.entrySet()) check(e.getValue() >= 0, "a count under 0"); } });
    check(m.values().stream().mapToLong(x -> x).sum() == all.sum(), "sum " + m.values().stream().mapToLong(x -> x).sum() + " of " + all.sum());
  }
  static void pool(int n, ExecutorService p) throws Exception {
    LongAdder ran = new LongAdder(), asked = new LongAdder();
    try { hammer(Math.min(n, 16), me -> { while (!stop) { List<Future<Integer>> f = new ArrayList<>(); for (int i = 0; i < 20; i++) { int x = i; f.add(p.submit(() -> { ran.increment(); return x * x; })); asked.increment(); } for (int i = 0; i < 20; i++) check(f.get(i).get(60, TimeUnit.SECONDS) == i * i, "a wrong answer"); } }); }
    finally { p.shutdown(); check(p.awaitTermination(60, TimeUnit.SECONDS), "does not end"); }
    check(ran.sum() == asked.sum(), "ran " + ran.sum() + " of " + asked.sum());
  }
  static final class Fib extends RecursiveTask<Integer> { final int n; Fib(int n) { this.n = n; } protected Integer compute() { if (n < 2) return n; Fib f = new Fib(n - 1); f.fork(); return new Fib(n - 2).compute() + f.join(); } }
  static final class Sum extends CountedCompleter<Void> { final long[] a; final int lo, hi; final LongAdder s; Sum(CountedCompleter<?> p, long[] a, int lo, int hi, LongAdder s) { super(p); this.a = a; this.lo = lo; this.hi = hi; this.s = s; }
    public void compute() { int l = lo, h = hi; while (h - l > 64) { int m = (l + h) >>> 1; addToPendingCount(1); new Sum(this, a, m, h, s).fork(); h = m; } long t = 0; for (int i = l; i < h; i++) t += a[i]; s.add(t); propagateCompletion(); } }

  interface Case { void run(int n) throws Exception; }
  static final Map<String, Case> cases = new LinkedHashMap<>();
  static {
    cases.put("synchronized", n -> { Object o = new Object(); Shared s = new Shared(); LongAdder all = new LongAdder(); hammer(n, me -> { while (!stop) { synchronized (o) { s.step(); } all.increment(); } }); check(s.a == all.sum(), "counted " + s.a + " of " + all.sum()); });
    cases.put("ReentrantLock", n -> { var l = new ReentrantLock(); exclusive(n, l::lock, l::unlock); });
    cases.put("ReentrantLock fair", n -> { var l = new ReentrantLock(true); exclusive(n, l::lock, l::unlock); });
    cases.put("ReentrantLock tryLock", n -> { var l = new ReentrantLock(); exclusive(n, () -> { try { while (!l.tryLock(1, TimeUnit.MILLISECONDS)); } catch (InterruptedException e) { throw new RuntimeException(e); } }, l::unlock); });
    cases.put("Semaphore 1", n -> { var l = new Semaphore(1); exclusive(n, l::acquireUninterruptibly, l::release); });
    cases.put("Semaphore 3", n -> { var l = new Semaphore(3); AtomicInteger in = new AtomicInteger(); hammer(n, me -> { while (!stop) { l.acquire(); check(in.incrementAndGet() <= 3, "more than 3"); in.decrementAndGet(); l.release(); } }); check(l.availablePermits() == 3, "permits " + l.availablePermits()); });
    cases.put("spin CAS", n -> { var l = new AtomicBoolean(); exclusive(n, () -> { while (!l.compareAndSet(false, true)) Thread.onSpinWait(); if (n > 8) Thread.yield(); }, () -> l.setRelease(false)); });
    cases.put("StampedLock write", n -> { var l = new StampedLock(); long[] st = {0}; exclusive(n, () -> { long s = l.writeLock(); st[0] = s; }, () -> l.unlockWrite(st[0])); });
    cases.put("StampedLock optimistic", n -> { var l = new StampedLock(); Shared s = new Shared(); LongAdder w = new LongAdder(); hammer(n, me -> { int k = me; while (!stop) if (k++ % 8 == 0) { long t = l.writeLock(); try { s.step(); w.increment(); } finally { l.unlockWrite(t); } }
      else { long t = l.tryOptimisticRead(), a = s.a, b = s.b; if (l.validate(t)) { if (a != b) check(false, "validated " + a + " " + b); } else { t = l.readLock(); try { check(s.a == s.b, "read torn"); long u = l.tryConvertToWriteLock(t); if (u != 0) { t = u; s.step(); w.increment(); } } finally { l.unlock(t); } } } }); check(s.a == w.sum(), "writes"); });
    cases.put("ReentrantReadWriteLock", n -> { var l = new ReentrantReadWriteLock(); readers(n, l.readLock(), l.writeLock()); });
    cases.put("ReentrantReadWriteLock fair", n -> { var l = new ReentrantReadWriteLock(true); readers(n, l.readLock(), l.writeLock()); });
    cases.put("StampedLock as ReadWriteLock", n -> { var l = new StampedLock(); readers(n, l.asReadLock(), l.asWriteLock()); });
    cases.put("Condition", n -> { var l = new ReentrantLock(); var full = l.newCondition(); var empty = l.newCondition(); var q = new ArrayDeque<Long>(); LongAdder in = new LongAdder(), out = new LongAdder(); int half = Math.max(1, n / 2); AtomicInteger giving = new AtomicInteger(half);
      hammer(half * 2, me -> { if (me < half) { for (long i = 1; !stop; i++) { l.lock(); try { while (q.size() == 4) full.await(); q.add(i); empty.signal(); } finally { l.unlock(); } in.add(i); } giving.decrementAndGet(); }
        else while (true) { l.lock(); try { while (q.isEmpty() && giving.get() > 0) empty.awaitNanos(2_000_000); Long x = q.poll(); if (x == null) break; out.add(x); full.signal(); } finally { l.unlock(); } } }); check(in.sum() == out.sum(), "in " + in.sum() + " out " + out.sum()); });
    Map<String, IntFunction<BlockingQueue<long[]>>> qs = new LinkedHashMap<>();
    qs.put("ArrayBlockingQueue", n -> new ArrayBlockingQueue<>(16)); qs.put("ArrayBlockingQueue fair", n -> new ArrayBlockingQueue<>(3, true)); qs.put("LinkedBlockingQueue", n -> new LinkedBlockingQueue<>(100)); qs.put("LinkedBlockingDeque", n -> new LinkedBlockingDeque<>(20));
    qs.put("SynchronousQueue", n -> new SynchronousQueue<>()); qs.put("SynchronousQueue fair", n -> new SynchronousQueue<>(true)); qs.put("LinkedTransferQueue", n -> new LinkedTransferQueue<>() { public void put(long[] x) { if (size() > 1000) try { transfer(x); return; } catch (InterruptedException e) { throw new RuntimeException(e); } super.put(x); } });
    qs.put("PriorityBlockingQueue", n -> new PriorityBlockingQueue<>(11, Comparator.comparingLong(x -> x[1])) { public void put(long[] x) { while (size() > 1000) Thread.yield(); super.put(x); } });
    qs.forEach((k, v) -> cases.put(k, n -> queue(n, !k.startsWith("Priority"), v.apply(n))));
    cases.put("DelayQueue", n -> { record D(long at, long v) implements Delayed { public long getDelay(TimeUnit u) { return u.convert(at - System.nanoTime(), TimeUnit.NANOSECONDS); } public int compareTo(Delayed o) { return Long.compare(at, ((D) o).at); } }
      var q = new DelayQueue<D>(); LongAdder in = new LongAdder(), out = new LongAdder(); hammer(n, me -> { SplittableRandom r = new SplittableRandom(me); for (long i = 1; !stop; i++) { q.add(new D(System.nanoTime() + r.nextInt(2_000_000), i)); in.add(i); D d = q.poll(3, TimeUnit.MILLISECONDS); if (d != null) { check(System.nanoTime() - d.at >= 0, "too early"); out.add(d.v); } } }); for (D d; (d = q.poll(100, TimeUnit.MILLISECONDS)) != null; ) out.add(d.v); check(in.sum() == out.sum(), "in out"); });
    cases.put("ConcurrentLinkedQueue", n -> { var q = new ConcurrentLinkedQueue<Long>(); bag(n, q::add, q::poll); });
    cases.put("ConcurrentLinkedDeque", n -> { var q = new ConcurrentLinkedDeque<Long>(); bag(n, x -> { if ((x & 1) == 0) q.addFirst(x); else q.addLast(x); }, () -> q.size() % 2 == 0 ? q.pollFirst() : q.pollLast()); });
    cases.put("ConcurrentSkipListSet", n -> { var q = new ConcurrentSkipListSet<Long>(); bag(n, x -> { if (!q.add(x)) check(false, "twice"); }, q::pollFirst); });
    cases.put("ConcurrentHashMap", n -> map(n, new ConcurrentHashMap<>(4)));
    cases.put("ConcurrentSkipListMap", n -> map(n, new ConcurrentSkipListMap<>()));
    cases.put("CopyOnWriteArrayList", n -> { var l = new CopyOnWriteArrayList<Long>(); LongAdder c = new LongAdder(); hammer(n, me -> { while (!stop) { l.add((long) me); c.increment(); if (l.size() > 200) if (l.remove((Object) (long) me)) c.decrement(); for (Long x : l) if (x == null) check(false, "null"); } }); check(l.size() == c.sum(), "size"); });
    cases.put("Atomics", n -> { var i = new AtomicInteger(); var l = new AtomicLong(); var a = new AtomicLongArray(4); var r = new AtomicReference<>(0L); var st = new AtomicStampedReference<>("x", 0); var up = AtomicLongFieldUpdater.newUpdater(Up.class, "v"); Up u = new Up(); var max = new LongAccumulator(Math::max, 0); LongAdder c = new LongAdder(), d = new LongAdder();
      hammer(n, me -> { while (!stop) { i.getAndIncrement(); l.addAndGet(3); a.incrementAndGet(me & 3); r.updateAndGet(x -> x + 1); int[] s = new int[1]; String o; do { o = st.get(s); } while (!st.compareAndSet(o, o, s[0], s[0] + 1)); up.getAndAdd(u, 2); max.accumulate(l.get()); c.increment(); d.add(2); } });
      long k = c.sum(); check(i.get() == (int) k && l.get() == 3 * k && a.get(0) + a.get(1) + a.get(2) + a.get(3) == k && r.get() == k && st.getStamp() == (int) k && u.v == 2 * k && max.get() <= 3 * k && d.sum() == 2 * k, "a count is off at " + k); });
    cases.put("Exchanger", n -> { var x = new Exchanger<Long>(); LongAdder gave = new LongAdder(), got = new LongAdder(); hammer(n, me -> { for (long i = 1; !stop; i++) { long v = i * 100 + me; try { long o = x.exchange(v, 5, TimeUnit.MILLISECONDS); gave.add(v); got.add(o); } catch (TimeoutException e) { } } }); check(gave.sum() == got.sum(), "gave " + gave.sum() + " got " + got.sum()); });
    cases.put("CyclicBarrier", n -> { AtomicLong trips = new AtomicLong(); var b = new CyclicBarrier(n, trips::incrementAndGet); AtomicLong most = new AtomicLong(); long rounds = Math.max(20, millis / 5); hammer(n, me -> { for (long i = 1; i <= rounds; i++) { b.await(60, TimeUnit.SECONDS); if (trips.get() < i || trips.get() > i + 1) check(false, "round " + i + " trips " + trips); } }); check(trips.get() == rounds, "trips " + trips); });
    cases.put("Phaser", n -> { var p = new Phaser(n); long[] at = new long[n]; int rounds = (int) Math.max(20, millis / 5); hammer(n, me -> { for (int i = 1; i <= rounds; i++) { at[me] = i; p.arriveAndAwaitAdvance(); for (long x : at) if (x < i || x > i + 1) check(false, "phase " + i + " saw " + x); p.arriveAndAwaitAdvance(); } p.arriveAndDeregister(); }); check(p.isTerminated(), "" + p); });
    cases.put("Phaser tiered", n -> { var root = new Phaser(); Phaser[] c = new Phaser[(n + 3) / 4]; for (int i = 0; i < c.length; i++) c[i] = new Phaser(root); for (int i = 0; i < n; i++) c[i / 4].register(); AtomicLong all = new AtomicLong(); int rounds = (int) Math.max(20, millis / 5); hammer(n, me -> { for (int i = 1; i <= rounds; i++) { all.incrementAndGet(); c[me / 4].arriveAndAwaitAdvance(); if (all.get() < (long) i * n) check(false, "early"); } }); check(all.get() == (long) n * rounds, "count"); });
    cases.put("CountDownLatch", n -> { AtomicReference<CountDownLatch[]> a = new AtomicReference<>(new CountDownLatch[] {new CountDownLatch(n)}); CountDownLatch[] ls = new CountDownLatch[200]; long[] v = new long[n]; for (int i = 0; i < 200; i++) ls[i] = new CountDownLatch(n); hammer(n, me -> { for (int i = 0; i < 200; i++) { v[me] = i; ls[i].countDown(); ls[i].await(); for (long x : v) if (x < i) check(false, "not seen"); } }); });
    cases.put("Pool fixed", n -> pool(n, Executors.newFixedThreadPool(Math.min(n, 32))));
    cases.put("Pool cached", n -> pool(Math.min(n, 4), Executors.newCachedThreadPool()));
    cases.put("Pool stealing", n -> pool(n, Executors.newWorkStealingPool(4)));
    cases.put("Pool scheduled", n -> pool(n, Executors.newScheduledThreadPool(4)));
    cases.put("Pool single", n -> pool(n, Executors.newSingleThreadExecutor()));
    cases.put("ThreadPoolExecutor full", n -> pool(n, new ThreadPoolExecutor(1, 4, 1, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(3), new ThreadPoolExecutor.CallerRunsPolicy())));
    cases.put("Scheduled rate", n -> { var p = Executors.newScheduledThreadPool(2); AtomicInteger c = new AtomicInteger(), in = new AtomicInteger(); var f = p.scheduleAtFixedRate(() -> { check(in.incrementAndGet() == 1, "beside itself"); c.incrementAndGet(); in.decrementAndGet(); }, 0, 1, TimeUnit.MILLISECONDS); for (int i = 0; c.get() < 20 && i < 6000; i++) Thread.sleep(10); f.cancel(false); p.shutdown(); check(p.awaitTermination(20, TimeUnit.SECONDS) && c.get() >= 20 && f.isCancelled(), "count " + c); });
    cases.put("ForkJoinPool", n -> { var p = new ForkJoinPool(Math.min(n, 16)); long[] a = LongStream.range(0, 20_000).toArray(); try { hammer(Math.min(n, 8), me -> { while (!stop) { check(p.invoke(new Fib(12)) == 144, "fib"); LongAdder s = new LongAdder(); p.invoke(new Sum(null, a, 0, a.length, s)); check(s.sum() == 199_990_000L, "sum " + s); } }); } finally { p.shutdown(); check(p.awaitTermination(60, TimeUnit.SECONDS), "does not end"); } });
    cases.put("Parallel streams", n -> hammer(Math.min(n, 8), me -> { while (!stop) { check(IntStream.range(0, 20_000).parallel().filter(x -> x % 3 == 0).asLongStream().sum() == 66_663_333L, "sum"); check(IntStream.range(0, 5000).parallel().boxed().collect(Collectors.groupingByConcurrent(x -> x % 7)).values().stream().mapToInt(List::size).sum() == 5000, "groups"); int[] s = new Random(me).ints(5000).toArray(); int[] c = s.clone(); Arrays.parallelSort(s); Arrays.sort(c); check(Arrays.equals(s, c), "sort"); } }));
    cases.put("CompletableFuture", n -> hammer(Math.min(n, 16), me -> { while (!stop) { var f = CompletableFuture.supplyAsync(() -> 1); var l = new ArrayList<CompletableFuture<Integer>>(); for (int i = 0; i < 10; i++) { int x = i; l.add(f.thenApplyAsync(v -> v + x).thenCombine(CompletableFuture.supplyAsync(() -> x), Integer::sum).handle((v, e) -> v)); }
      CompletableFuture.allOf(l.toArray(new CompletableFuture[0])).get(60, TimeUnit.SECONDS); int s = 0; for (var x : l) s += x.join(); check(s == 100, "sum " + s); var bad = CompletableFuture.supplyAsync(() -> { if (true) throw new IllegalStateException("x"); return 1; }).exceptionally(e -> 7); check(bad.get(60, TimeUnit.SECONDS) == 7, "exceptionally"); var t = new CompletableFuture<Integer>().completeOnTimeout(5, 1, TimeUnit.MILLISECONDS); check(t.get(60, TimeUnit.SECONDS) == 5, "timeout"); check((int) CompletableFuture.anyOf(l.toArray(new CompletableFuture[0])).join() < 20, "any"); } }));
    cases.put("Flow", n -> { AtomicLong got = new AtomicLong(); long[] sent = {0}; int subs = Math.min(n, 8); CountDownLatch done = new CountDownLatch(subs); try (var p = new SubmissionPublisher<Long>(ForkJoinPool.commonPool(), 16)) { for (int i = 0; i < subs; i++) p.subscribe(new Flow.Subscriber<>() { Flow.Subscription s; long last; public void onSubscribe(Flow.Subscription x) { s = x; x.request(3); } public void onNext(Long v) { if (v != last + 1) check(false, "after " + last + " " + v); last = v; got.addAndGet(v); s.request(1); } public void onError(Throwable e) { check(false, "" + e); done.countDown(); } public void onComplete() { done.countDown(); } });
      long end = System.nanoTime() + millis * 1_000_000; for (long i = 1; System.nanoTime() < end; i++) { p.submit(i); sent[0] += i; } } check(done.await(60, TimeUnit.SECONDS), "not complete"); check(got.get() == sent[0] * subs, "got " + got); });
    cases.put("LockSupport", n -> { Thread[] t = new Thread[n]; AtomicInteger turn = new AtomicInteger(); AtomicLong c = new AtomicLong(); hammer(n, me -> { t[me] = Thread.currentThread(); int rounds = (int) Math.max(200, millis) / n; for (int i = 0; i < rounds; i++) { while (turn.get() != me) LockSupport.parkNanos(20_000_000); c.incrementAndGet(); int next = (me + 1) % n; turn.set(next); LockSupport.unpark(t[next]); } }); check(c.get() == (long) ((int) Math.max(200, millis) / n) * n, "turns " + c); });
    cases.put("Interrupts", n -> { var l = new ReentrantLock(); Thread[] t = new Thread[n]; LongAdder hit = new LongAdder(), in = new LongAdder(); long[] plain = {0}; hammer(n, me -> { t[me] = Thread.currentThread(); SplittableRandom r = new SplittableRandom(me); while (!stop) { Thread o = t[r.nextInt(n)]; if (o != null && r.nextInt(4) == 0) o.interrupt(); try { l.lockInterruptibly(); try { plain[0]++; in.increment(); } finally { l.unlock(); } } catch (InterruptedException e) { hit.increment(); } } Thread.interrupted(); }); check(plain[0] == in.sum() && !l.isLocked() && !l.hasQueuedThreads(), "lock " + l); });
    cases.put("Published objects", n -> { Box[] slot = new Box[1]; hammer(n, me -> { for (int i = 1; !stop; i++) if (me % 2 == 0) slot[0] = new Box(i); else { Box b = slot[0]; if (b != null && (b.a == 0 || b.b.length != 3 || b.b[2] != b.a || !b.s.equals("v" + b.a % 10))) check(false, "half made"); } }); });
    cases.put("ThreadLocal", n -> { ThreadLocal<long[]> tl = ThreadLocal.withInitial(() -> new long[1]); hammer(n, me -> { long k = 0; while (!stop) { tl.get()[0]++; k++; } check(tl.get()[0] == k, "another's"); tl.remove(); }); });
  }
  static class Up { volatile long v; }
  static final class Box { final int a; final int[] b; final String s; Box(int x) { a = x; b = new int[] {0, 0, x}; s = "v" + x % 10; } }

  public static void main(String[] args) throws Exception {
    millis = Long.parseLong(args[0]); String only = null; List<Integer> ns = new ArrayList<>();
    for (int i = 1; i < args.length; i++) if (args[i].startsWith("/")) only = args[i].substring(1, args[i].length() - 1); else ns.add(Integer.parseInt(args[i]));
    int bad = 0;
    for (var c : cases.entrySet()) { if (only != null && !c.getKey().contains(only)) continue; StringBuilder b = new StringBuilder(c.getKey());
      for (int n : ns) { wrong.clear(); try { c.getValue().run(n); } catch (Throwable e) { check(false, "" + e); } b.append(' ').append(n).append(wrong.isEmpty() ? " ok" : " WRONG " + wrong); if (!wrong.isEmpty()) bad++; }
      System.out.println(b); }
    System.out.println("wrong " + bad); System.exit(0);
  }
}
