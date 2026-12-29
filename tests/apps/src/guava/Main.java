import com.google.common.collect.*;
import com.google.common.hash.*;
import com.google.common.cache.*;
import com.google.common.graph.*;
import com.google.common.util.concurrent.*;
import com.google.common.base.*;
import java.util.concurrent.*;
public class Main {
    public static void main(String[] a) throws Exception {
        var mm = TreeMultimap.<Integer, Integer>create(); for (int i = 0; i < 100000; i++) mm.put(i % 100, i);
        System.out.println(mm.size() + " " + mm.get(7).last());
        var bf = BloomFilter.create(Funnels.integerFunnel(), 100000, 0.01); for (int i = 0; i < 100000; i++) bf.put(i);
        int fp = 0; for (int i = 100000; i < 200000; i++) if (bf.mightContain(i)) fp++; System.out.println(fp);
        System.out.println(Hashing.murmur3_128().hashString("orivon", Charsets.UTF_8) + " " + Hashing.sipHash24().hashLong(42) + " " + Hashing.crc32c().hashString("x", Charsets.UTF_8));
        LoadingCache<Integer, Long> c = CacheBuilder.newBuilder().maximumSize(100).recordStats().build(CacheLoader.from(k -> (long) k * k));
        for (int i = 0; i < 20000; i++) c.get(i % 150); System.out.println(c.stats().hitCount() + " " + c.size());
        var g = GraphBuilder.directed().<Integer>build(); for (int i = 1; i < 2000; i++) g.putEdge(i / 2, i);
        System.out.println(Iterables.size(Traverser.forGraph(g).breadthFirst(0)) + " " + Graphs.hasCycle(g));
        var ex = MoreExecutors.listeningDecorator(Executors.newFixedThreadPool(4));
        var fs = new java.util.ArrayList<ListenableFuture<Integer>>(); for (int i = 0; i < 1000; i++) { int k = i; fs.add(ex.submit(() -> k)); }
        System.out.println(Futures.transform(Futures.allAsList(fs), l -> l.stream().mapToInt(x -> x).sum(), ex).get()); ex.shutdown();
        System.out.println(Joiner.on(',').join(Splitter.on(CharMatcher.whitespace()).omitEmptyStrings().split(" a  b c ")) + " " + ImmutableSortedMap.of("b", 2, "a", 1) + " " + Sets.powerSet(ImmutableSet.of(1, 2, 3)).size());
    }
}
