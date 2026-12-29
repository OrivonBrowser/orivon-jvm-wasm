import net.bytebuddy.*;
import net.bytebuddy.implementation.*;
import net.bytebuddy.implementation.bind.annotation.*;
import static net.bytebuddy.matcher.ElementMatchers.*;
public class Main {
    public static class Greeter { public String greet(String n) { return "hi " + n; } public int n() { return 1; } }
    public static class Spy { public static String intercept(@SuperCall java.util.concurrent.Callable<String> sup, @Argument(0) String a) throws Exception { return "[" + sup.call() + "|" + a.length() + "]"; } }
    public static void main(String[] a) throws Exception {
        for (int i = 0; i < 100; i++) {
            var t = new ByteBuddy().subclass(Greeter.class).method(named("greet")).intercept(MethodDelegation.to(Spy.class)).method(named("n")).intercept(FixedValue.value(i))
                .make().load(Main.class.getClassLoader()).getLoaded().getConstructor().newInstance();
            if (i % 25 == 0) System.out.println(t.greet("you" + i) + " " + t.n());
        }
    }
}
