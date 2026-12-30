public class Ask {
    public static void main(String[] a) throws Exception {
        var c = (java.net.HttpURLConnection) java.net.URI.create(a[0]).toURL().openConnection();
        System.out.println(c.getResponseCode() + " " + new String(c.getInputStream().readAllBytes()));
    }
}
