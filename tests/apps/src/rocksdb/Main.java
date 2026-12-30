public class Main {
    public static void main(String[] a) {
        try { org.rocksdb.RocksDB.loadLibrary(); try (var o = new org.rocksdb.Options().setCreateIfMissing(true); var db = org.rocksdb.RocksDB.open(o, "r")) { db.put("k".getBytes(), "v".getBytes()); System.out.println(new String(db.get("k".getBytes()))); } }
        catch (Throwable t) { while (t.getCause() != null) t = t.getCause(); System.out.println(t.getClass().getName() + ": " + t.getMessage()); }
    }
}
