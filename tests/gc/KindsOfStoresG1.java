// vm: -XX:+UseG1GC -XX:G1HeapRegionSize=1m -XX:+ExplicitGCInvokesConcurrent -Xmx96m -Xmn8m
// timeout: 180
// KindsOfStores with this collector.
public class KindsOfStoresG1 {
    public static void main(String[] args) throws Exception { KindsOfStores.main(args); }
}
