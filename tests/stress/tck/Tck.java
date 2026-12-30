import java.util.*;
import java.util.stream.*;
import junit.framework.*;

/** Tck <pattern>: the tests of JSR166TestCase whose `<method>(<class>)` matches, each named before it runs, so that a crash or a hang says where. */
public class Tck {
    static void collect(Test t, List<Test> to) {
        if (t instanceof TestSuite s) Collections.list(s.tests()).forEach(x -> collect(x, to)); else to.add(t);
    }
    public static void main(String[] a) {
        List<Test> all = new ArrayList<>();
        collect(JSR166TestCase.suite(), all);
        TestResult r = new TestResult();
        int[] ran = {0};
        r.addListener(new TestListener() {
            long began;
            public void startTest(Test t) { System.out.println("start " + t); began = System.nanoTime(); }
            public void endTest(Test t) { ran[0]++; long ms = (System.nanoTime() - began) / 1_000_000; if (ms > 5000) System.out.println("slow " + t + " " + ms + " ms"); }
            void say(String what, Test t, Throwable e) {
                System.out.println(what + " " + t + " " + e.toString().replaceAll("\\s+", " "));
                Arrays.stream(e.getStackTrace()).limit(12).forEach(f -> System.out.println("    at " + f));
            }
            public void addError(Test t, Throwable e) { say("ERROR", t, e); }
            public void addFailure(Test t, AssertionFailedError e) { say("FAILURE", t, e); }
        });
        for (Test t : all) if (t.toString().matches(a[0])) t.run(r);
        System.out.println("ran " + ran[0] + ", failures " + r.failureCount() + ", errors " + r.errorCount());
        System.exit(r.wasSuccessful() ? 0 : 1);
    }
}
