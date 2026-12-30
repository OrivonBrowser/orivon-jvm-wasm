import org.xbill.DNS.*;
import java.net.*;
public class Main {
    public static void main(String[] args) throws Exception {
        var sock = new DatagramSocket(0, InetAddress.getByName("127.0.0.1"));
        var t = new Thread(() -> {
            try {
                while (true) {
                    var p = new DatagramPacket(new byte[512], 512); sock.receive(p);
                    var q = new Message(java.util.Arrays.copyOf(p.getData(), p.getLength()));
                    var r = new Message(q.getHeader().getID()); r.getHeader().setFlag(Flags.QR);
                    r.addRecord(q.getQuestion(), Section.QUESTION);
                    r.addRecord(new ARecord(q.getQuestion().getName(), DClass.IN, 60, InetAddress.getByName("10.1.2." + q.getQuestion().getName().labels())), Section.ANSWER);
                    var w = r.toWire(); sock.send(new DatagramPacket(w, w.length, p.getSocketAddress()));
                }
            } catch (Exception e) { }
        }); t.setDaemon(true); t.start();
        var res = new SimpleResolver(new InetSocketAddress("127.0.0.1", sock.getLocalPort()));
        for (String n : new String[] {"a.test.", "b.a.test.", "c.b.a.test."}) {
            var m = res.send(Message.newQuery(org.xbill.DNS.Record.newRecord(Name.fromString(n), Type.A, DClass.IN)));
            System.out.println(n + " " + ((ARecord) m.getSection(Section.ANSWER).get(0)).getAddress().getHostAddress());
        }
        System.exit(0);
    }
}
