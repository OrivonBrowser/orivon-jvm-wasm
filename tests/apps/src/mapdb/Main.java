import org.mapdb.*;
public class Main {
    public static void main(String[] a) {
        for (int round = 0; round < 2; round++) {
            DB db = DBMaker.fileDB("m.db").transactionEnable().closeOnJvmShutdown().make();
            var m = db.hashMap("m", Serializer.INTEGER, Serializer.STRING).createOrOpen();
            var t = db.treeMap("t", Serializer.LONG, Serializer.LONG).createOrOpen();
            if (round == 0) for (int i = 0; i < 30000; i++) { m.put(i, "v" + i * 3); t.put((long) (i * 7919 % 30011), (long) i); }
            db.commit();
            System.out.println(m.size() + " " + m.get(777) + " " + t.firstKey2() + " " + t.lastKey2() + " " + t.subMap(100L, 200L).size());
            db.close();
        }
    }
}
