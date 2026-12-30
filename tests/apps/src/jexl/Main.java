import org.apache.commons.jexl3.*;
public class Main {
    public static void main(String[] a) {
        JexlEngine j = new JexlBuilder().create();
        var s = j.createScript("var t = 0; for (var i : 1..n) { t = t + i * i; } t", "n");
        for (int i = 0; i < 20; i++) s.execute(null, 500);
        System.out.println(s.execute(null, 100000));
    }
}
