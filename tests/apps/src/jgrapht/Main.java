import org.jgrapht.graph.*;
import org.jgrapht.alg.shortestpath.*;
import org.jgrapht.alg.spanning.KruskalMinimumSpanningTree;
import org.jgrapht.alg.connectivity.KosarajuStrongConnectivityInspector;
import org.jgrapht.alg.scoring.PageRank;
import org.jgrapht.alg.color.GreedyColoring;
public class Main {
    public static void main(String[] args) {
        var g = new DefaultDirectedWeightedGraph<Integer, DefaultWeightedEdge>(DefaultWeightedEdge.class);
        var r = new java.util.Random(5);
        for (int i = 0; i < 3000; i++) g.addVertex(i);
        for (int i = 0; i < 20000; i++) { int a = r.nextInt(3000), b = r.nextInt(3000); if (a != b) { var e = g.addEdge(a, b); if (e != null) g.setEdgeWeight(e, 1 + r.nextInt(100)); } }
        var d = new DijkstraShortestPath<>(g).getPaths(0);
        double s = 0; for (int i = 1; i < 3000; i++) { double w = d.getWeight(i); if (w < 1e18) s += w; } System.out.println(s);
        System.out.println(new KosarajuStrongConnectivityInspector<>(g).stronglyConnectedSets().size());
        System.out.println(new KruskalMinimumSpanningTree<>(g).getSpanningTree().getWeight());
        var pr = new PageRank<>(g, 0.85, 30).getScores(); System.out.println(String.format("%.8f", pr.values().stream().mapToDouble(x -> x).max().getAsDouble()));
        System.out.println(new GreedyColoring<>(g).getColoring().getNumberColors());
    }
}
