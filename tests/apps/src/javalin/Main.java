import io.javalin.Javalin;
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
        var app = Javalin.create().get("/a/{x}", c -> c.result("javalin " + c.pathParam("x"))).start("127.0.0.1", 0);
        get("http://127.0.0.1:" + app.port() + "/a/7");
        app.stop();
    }
}
