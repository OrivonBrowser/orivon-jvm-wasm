import com.esotericsoftware.kryo.*;
import com.esotericsoftware.kryo.io.*;
import java.util.*;
public class Main {
    public static class P { int id; String name; double[] v; P next; public P() {} }
    public static void main(String[] a) {
        var k = new Kryo(); k.setRegistrationRequired(false); k.setReferences(true);
        P head = null;
        var list = new ArrayList<P>();
        for (int i = 0; i < 3000; i++) { var p = new P(); p.id = i; p.name = "p" + (i % 100); p.v = new double[] {i, i / 3.0}; p.next = head; if (i % 50 != 0) head = p; list.add(p); }
        byte[] bytes = null;
        for (int r = 0; r < 20; r++) {
            var o = new Output(1 << 16, -1); k.writeObject(o, new ArrayList<>(list.subList(0, 500))); bytes = o.toBytes();
            @SuppressWarnings("unchecked") ArrayList<P> back = k.readObject(new Input(bytes), ArrayList.class);
            if (r == 19) System.out.println(back.size() + " " + back.get(499).id + " " + back.get(499).next.name);
        }
        System.out.println(bytes.length);
        var c = k.copy(list.get(10)); System.out.println(c.id + " " + c.v[1]);
    }
}
