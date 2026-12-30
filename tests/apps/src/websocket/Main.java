import org.java_websocket.server.WebSocketServer;
import org.java_websocket.client.WebSocketClient;
import org.java_websocket.WebSocket;
import org.java_websocket.handshake.*;
import java.net.*;
import java.util.concurrent.*;
public class Main {
    public static void main(String[] args) throws Exception {
        var up = new CountDownLatch(1); var done = new CountDownLatch(500);
        var s = new WebSocketServer(new InetSocketAddress("127.0.0.1", 0), 2) {
            public void onOpen(WebSocket c, ClientHandshake h) {} public void onClose(WebSocket c, int a, String b, boolean r) {}
            public void onMessage(WebSocket c, String m) { c.send("echo " + m); } public void onError(WebSocket c, Exception e) { e.printStackTrace(); } public void onStart() { up.countDown(); }
        };
        s.start(); up.await();
        var c = new WebSocketClient(new URI("ws://127.0.0.1:" + s.getPort())) {
            public void onOpen(ServerHandshake h) {} public void onClose(int a, String b, boolean r) {} public void onError(Exception e) { e.printStackTrace(); }
            public void onMessage(String m) { done.countDown(); }
        };
        c.connectBlocking();
        for (int i = 0; i < 500; i++) c.send("m" + i + "y".repeat(i * 5));
        System.out.println(done.await(60, TimeUnit.SECONDS));
        c.closeBlocking(); s.stop(1000); System.exit(0);
    }
}
