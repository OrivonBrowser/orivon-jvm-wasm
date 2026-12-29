import org.apache.activemq.broker.BrokerService;
import org.apache.activemq.ActiveMQConnectionFactory;
import jakarta.jms.*;
public class Main {
    public static void main(String[] args) throws Exception {
        var b = new BrokerService(); b.setPersistent(false); b.setUseJmx(false);
        var t = b.addConnector("tcp://127.0.0.1:0"); b.start(); b.waitUntilStarted();
        var f = new ActiveMQConnectionFactory(t.getPublishableConnectString().replaceAll("//[^:]+:", "//127.0.0.1:"));
        try (var c = f.createConnection()) {
            c.start(); var s = c.createSession(false, Session.AUTO_ACKNOWLEDGE); var q = s.createQueue("q");
            var p = s.createProducer(q); for (int i = 0; i < 500; i++) p.send(s.createTextMessage("m" + i));
            var r = s.createConsumer(q); int n = 0; String last = null; Message m;
            while (n < 500 && (m = r.receive(10000)) != null) { n++; last = ((TextMessage) m).getText(); }
            System.out.println(n + " " + last);
        }
        b.stop(); b.waitUntilStopped(); System.exit(0);
    }
}
