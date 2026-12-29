public class Main {
    public static void main(String[] a) {
        try (var c = java.sql.DriverManager.getConnection("jdbc:sqlite:x.db")) { System.out.println("opened"); }
        catch (Throwable t) { while (t.getCause() != null) t = t.getCause(); System.out.println(t.getClass().getName() + ": " + t.getMessage()); }
    }
}
