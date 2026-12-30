public class Main {
    public static void main(String[] a) throws Exception {
        var server = com.sun.net.httpserver.HttpServer.create(new java.net.InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/x", e -> { e.sendResponseHeaders(200, 2); e.getResponseBody().write("ok".getBytes()); e.close(); });
        server.start();
        var c = java.net.http.HttpClient.newHttpClient();
        for (int i = 0; i < 5; i++) System.out.println(c.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/x")).build(), java.net.http.HttpResponse.BodyHandlers.ofString()).body());
        server.stop(0);
        System.exit(0);
    }
}
