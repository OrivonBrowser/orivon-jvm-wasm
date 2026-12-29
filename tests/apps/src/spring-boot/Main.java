package demo;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.web.bind.annotation.*;
import org.springframework.jdbc.core.JdbcTemplate;
@SpringBootApplication
@RestController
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

    private final JdbcTemplate jdbc;
    public Main(JdbcTemplate jdbc) { this.jdbc = jdbc; }
    public record Item(int id, String name) {}
    @GetMapping("/items/{n}")
    public java.util.List<Item> items(@PathVariable("n") int n) { return jdbc.query("select id, name from item where id < ? order by id", (r, i) -> new Item(r.getInt(1), r.getString(2)), n); }
    @org.springframework.context.annotation.Bean
    org.springframework.boot.CommandLineRunner fill() { return a -> { jdbc.execute("create table item(id int primary key, name varchar(20))"); for (int i = 0; i < 50; i++) jdbc.update("insert into item values (?, ?)", i, "i" + i); }; }
    public static void main(String[] args) throws Exception {
        var ctx = SpringApplication.run(Main.class, "--server.port=0", "--spring.main.banner-mode=off", "--logging.level.root=warn", "--spring.datasource.url=jdbc:h2:mem:s");
        int port = ((org.springframework.boot.web.context.WebServerApplicationContext) ctx).getWebServer().getPort();
        get("http://127.0.0.1:" + port + "/items/3");
        System.exit(SpringApplication.exit(ctx));
    }
}
