import io.undertow.Undertow;
public class Main {
    static void get(String url) throws Exception {
        var c = java.net.http.HttpClient.newBuilder().version(java.net.http.HttpClient.Version.HTTP_1_1).build();
        var r = c.send(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).build(), java.net.http.HttpResponse.BodyHandlers.ofString());
        System.out.println(r.statusCode() + " " + r.body());
        var fs = new java.util.ArrayList<java.util.concurrent.CompletableFuture<Integer>>();
        for (int i = 0; i < 100; i++) fs.add(c.sendAsync(java.net.http.HttpRequest.newBuilder(java.net.URI.create(url)).build(), java.net.http.HttpResponse.BodyHandlers.ofString()).thenApply(x -> x.body().length()));
        int t = 0; for (var f : fs) t += f.get(); System.out.println(t);
        // A program beside the server asks too.
        var p = new ProcessBuilder(System.getProperty("java.home") + "/bin/java", "-XX:-UsePerfData", "-Xlog:disable", "-cp", System.getProperty("java.class.path"), "Ask", url).redirectError(ProcessBuilder.Redirect.INHERIT).start();
        System.out.print("child: " + new String(p.getInputStream().readAllBytes()));
        System.out.println("child exit " + p.waitFor());
    }

    public static void main(String[] args) throws Exception {
        var s = Undertow.builder().addHttpListener(0, "127.0.0.1").setIoThreads(2).setWorkerThreads(4).setHandler(x -> x.getResponseSender().send("undertow " + x.getRequestPath())).build();
        s.start();
        get("http://127.0.0.1:" + ((java.net.InetSocketAddress) s.getListenerInfo().get(0).getAddress()).getPort() + "/a");
        s.stop();
        System.exit(0);
    }
}
