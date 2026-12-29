// vm: -Xmx96m -XX:+UseG1GC -XX:InitiatingHeapOccupancyPercent=5 -XX:+ExplicitGCInvokesConcurrent
public class MovingGraphG1 {
    public static void main(String[] args) throws Exception { MovingGraph.main(args); }
}
