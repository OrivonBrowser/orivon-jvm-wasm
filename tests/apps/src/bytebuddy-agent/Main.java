import net.bytebuddy.*;
import net.bytebuddy.agent.ByteBuddyAgent;
import net.bytebuddy.implementation.FixedValue;
import net.bytebuddy.dynamic.loading.ClassReloadingStrategy;
import static net.bytebuddy.matcher.ElementMatchers.*;
public class Main {
    public static class T { public String s() { return "old"; } }
    public static void main(String[] a) {
        try {
            ByteBuddyAgent.install();
            System.out.println(new T().s());
            new ByteBuddy().redefine(T.class).method(named("s")).intercept(FixedValue.value("new")).make().load(T.class.getClassLoader(), ClassReloadingStrategy.fromInstalledAgent());
            System.out.println(new T().s());
        } catch (Throwable t) { System.out.println("failed: " + t.getClass().getName() + ": " + t.getMessage()); }
    }
}
