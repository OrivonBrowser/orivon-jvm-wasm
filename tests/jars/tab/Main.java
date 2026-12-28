import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.DatagramPacket;
import java.net.DatagramSocket;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.SocketTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyStore;
import java.util.Base64;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import javax.net.ssl.KeyManagerFactory;
import javax.net.ssl.SSLContext;
import javax.net.ssl.SSLException;
import javax.net.ssl.SSLServerSocket;
import javax.net.ssl.SSLSocket;
import javax.net.ssl.TrustManagerFactory;

/**
 * An ordinary Java program that does what a page alone cannot: it serves HTTP, dials another server by TCP and UDP, starts a
 * second program and writes a file. The browser's end-to-end test runs it in a tab, and its stand-in in C prints the same lines.
 */
public class Main {
    static final InetAddress HERE = InetAddress.getLoopbackAddress();

    public static void main(String[] args) throws Exception {
        switch (args.length == 0 ? "" : args[0]) {
            case "serve" -> serve(Integer.parseInt(args[1]));
            case "dial" -> System.exit(dial(Integer.parseInt(args[1]), Integer.parseInt(args[2])) ? 0 : 1);
            case "child" -> child();
            case "say" -> { System.out.println("said by the second program: " + args[1]); System.exit(5); }
            case "write" -> write(args[1], args[2]);
            case "read" -> System.out.println("read " + Files.readString(Path.of(args[1])));
            case "tls" -> tls(Integer.parseInt(args[1]));
            case "all" -> {
                write(args[4], "written beside a server");
                dial(Integer.parseInt(args[2]), Integer.parseInt(args[3]));
                child();
                serve(Integer.parseInt(args[1]));
            }
            default -> { System.out.println("usage: serve | dial | child | say | write | read | tls | all"); System.exit(64); }
        }
    }

    static void write(String file, String text) throws IOException {
        Files.writeString(Path.of(file), text);
        System.out.println("wrote " + Files.size(Path.of(file)) + " bytes");
    }

    /** Serves until it is asked for /stop. */
    static void serve(int port) throws Exception {
        HttpServer server;
        try {
            server = HttpServer.create(new InetSocketAddress(HERE, port), 0);
        } catch (IOException refused) {
            System.out.println("serve refused: " + refused.getMessage());
            System.exit(1);
            return;
        }
        CountDownLatch stopped = new CountDownLatch(1);
        server.createContext("/", (exchange) -> answer(exchange, "text/html; charset=utf-8",
            "<!doctype html><html><head><title>page of the program</title></head><body><h1>served by the program</h1></body></html>"));
        server.createContext("/echo", (exchange) -> answer(exchange, "text/plain; charset=utf-8",
            exchange.getRequestMethod() + " " + exchange.getRequestURI() + " " + new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)));
        server.createContext("/stop", (exchange) -> { answer(exchange, "text/plain; charset=utf-8", "stopping"); stopped.countDown(); });
        server.start();
        System.out.println("listening on " + server.getAddress().getPort());
        stopped.await();
        server.stop(1);
        System.out.println("stopped");
    }

    static void answer(HttpExchange exchange, String type, String text) throws IOException {
        byte[] body = text.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.sendResponseHeaders(200, body.length);
        try (var out = exchange.getResponseBody()) { out.write(body); }
    }

    /** Asks a server by TCP and another by UDP; true when both answered. */
    static boolean dial(int tcp, int udp) {
        boolean both = true;
        try (Socket socket = new Socket(HERE, tcp)) {
            socket.setSoTimeout(10_000);
            socket.getOutputStream().write("ping by TCP\n".getBytes(StandardCharsets.UTF_8));
            var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            System.out.println("TCP answered: " + in.readLine());
        } catch (IOException refused) {
            System.out.println("TCP refused: " + refused.getMessage());
            both = false;
        }
        try (DatagramSocket socket = new DatagramSocket()) {
            socket.setSoTimeout(5_000);
            byte[] out = "ping by UDP".getBytes(StandardCharsets.UTF_8);
            socket.send(new DatagramPacket(out, out.length, HERE, udp));
            DatagramPacket in = new DatagramPacket(new byte[1500], 1500);
            socket.receive(in);
            System.out.println("UDP answered: " + new String(in.getData(), 0, in.getLength(), StandardCharsets.UTF_8));
        } catch (SocketTimeoutException silent) {
            System.out.println("UDP silent");
            both = false;
        } catch (IOException refused) {
            System.out.println("UDP refused: " + refused.getMessage());
            both = false;
        }
        return both;
    }

    /** The certificate in the jar as this side's own (`own`), and as the one it trusts (`trusts`). */
    static SSLContext secured(boolean own, boolean trusts) throws Exception {
        char[] password = "changeit".toCharArray();
        KeyStore held = KeyStore.getInstance("PKCS12");
        try (var in = Main.class.getResourceAsStream("/server.p12")) { held.load(in, password); }
        var keys = KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
        keys.init(held, password);
        var trust = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
        KeyStore none = KeyStore.getInstance("PKCS12");
        none.load(null, null);
        none.setCertificateEntry("own", held.getCertificate("server"));
        trust.init(none);
        SSLContext context = SSLContext.getInstance("TLS");
        context.init(own ? keys.getKeyManagers() : null, trusts ? trust.getTrustManagers() : null, null);
        if (own) System.out.println("certificate " + Base64.getEncoder().encodeToString(held.getCertificate("server").getEncoded()));
        return context;
    }

    /** Serves TLS with a certificate of its own to four who dial: itself by TLS 1.3 and 1.2, itself trusting only the well-known authorities, and somebody else. */
    static void tls(int port) throws Exception {
        try (SSLServerSocket server = (SSLServerSocket) secured(true, false).getServerSocketFactory().createServerSocket(port, 50, HERE)) {
            Thread serving = new Thread(() -> {
                for (int i = 0; i < 4; i++) {
                    try (var socket = server.accept()) {
                        var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
                        String line = in.readLine();
                        if (line != null) socket.getOutputStream().write(("heard " + line + "\n").getBytes(StandardCharsets.UTF_8));
                    } catch (IOException refusedByTheClient) {
                        // The third ends the handshake, and says so itself.
                    }
                }
            });
            serving.start();
            SSLContext trusting = secured(false, true);
            for (String version : new String[] {"TLSv1.3", "TLSv1.2"}) System.out.println(ask(trusting, port, version));
            System.out.println(ask(secured(false, false), port, "TLSv1.3"));
            System.out.println("waiting for another");
            serving.join();
        }
        System.out.println("done");
    }

    static String ask(SSLContext context, int port, String version) throws IOException {
        try (SSLSocket socket = (SSLSocket) context.getSocketFactory().createSocket("localhost", port)) {
            socket.setEnabledProtocols(new String[] {version});
            var checked = socket.getSSLParameters();
            checked.setEndpointIdentificationAlgorithm("HTTPS");
            socket.setSSLParameters(checked);
            socket.getOutputStream().write((version + "\n").getBytes(StandardCharsets.UTF_8));
            var in = new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            return in.readLine() + " by " + socket.getSession().getCipherSuite() + " from " + socket.getSession().getPeerPrincipal();
        } catch (SSLException refused) {
            return "refused: " + refused.getMessage();
        }
    }

    /** Starts this program a second time, as a program of its own. */
    static void child() throws Exception {
        Process second = new ProcessBuilder(List.of(Path.of(System.getProperty("java.home"), "bin", "java").toString(),
            "-cp", System.getProperty("java.class.path"), "Main", "say", "hello")).redirectErrorStream(true).start();
        second.getOutputStream().close();
        String said = new String(second.getInputStream().readAllBytes(), StandardCharsets.UTF_8).strip();
        System.out.println(said);
        System.out.println("the second program ended with " + second.waitFor());
    }
}
