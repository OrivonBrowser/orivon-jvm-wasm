// needs: network
// jars: tomcat-embed-core-10.1.63.jar tomcat-annotations-api-10.1.63.jar
// timeout: 180
import java.io.*;
import java.net.*;
import java.net.http.*;
import java.util.logging.*;
import jakarta.servlet.http.*;
import org.apache.catalina.Context;
import org.apache.catalina.startup.Tomcat.FixContextListener;

public class Tomcat {
  public static void main(String[] args) throws Exception {
    Logger.getLogger("").setLevel(Level.SEVERE);
    var t = new org.apache.catalina.startup.Tomcat(); t.setBaseDir(new File("tc").getAbsolutePath()); t.setPort(0); t.getConnector().setProperty("address", "127.0.0.1");
    Context x = t.addContext("", null);
    org.apache.catalina.startup.Tomcat.addServlet(x, "s", new HttpServlet() {
      protected void doGet(HttpServletRequest q, HttpServletResponse r) throws IOException { r.setContentType("text/plain"); r.getWriter().write("tomcat " + q.getRequestURI() + " " + q.getParameter("a")); }
      protected void doPost(HttpServletRequest q, HttpServletResponse r) throws IOException { r.getWriter().write("got " + q.getInputStream().readAllBytes().length); }
    });
    x.addServletMappingDecoded("/*", "s"); t.start();
    String base = "http://127.0.0.1:" + t.getConnector().getLocalPort(); HttpClient h = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).proxy(HttpClient.Builder.NO_PROXY).build();
    for (int i = 0; i < 5; i++) System.out.println(h.send(HttpRequest.newBuilder(URI.create(base + "/x/" + i + "?a=" + i)).build(), HttpResponse.BodyHandlers.ofString()).body());
    System.out.println(h.send(HttpRequest.newBuilder(URI.create(base + "/up")).POST(HttpRequest.BodyPublishers.ofByteArray(new byte[200000])).build(), HttpResponse.BodyHandlers.ofString()).body());
    t.stop(); t.destroy(); System.out.println("stopped");
  }
}
