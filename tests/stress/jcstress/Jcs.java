import java.util.ArrayList;
import java.util.List;
import java.util.TreeMap;
import org.openjdk.jcstress.annotations.Expect;
import org.openjdk.jcstress.infra.StateCase;
import org.openjdk.jcstress.infra.Status;
import org.openjdk.jcstress.infra.TestInfo;
import org.openjdk.jcstress.infra.collectors.TestResult;
import org.openjdk.jcstress.infra.runners.ForkedTestConfig;
import org.openjdk.jcstress.infra.runners.Runner;
import org.openjdk.jcstress.infra.runners.TestList;

/**
 * Runs the tests of jcstress one after another in this virtual machine, without the processes, sockets and probes of its own
 * harness, so that it runs in a page too.
 *
 *   Jcs <k> <n> <from> <count> <milliseconds> <filter> [list]
 *
 * Shard k (from 0) of n of the tests whose name matches the filter, from the <from>th of the shard on, <count> of them. A line a test:
 *   <verdict> <number> <name> | <state>=<count><kind> ...
 * Verdicts: ok, INTERESTING (a state the test calls allowed but surprising), FORBIDDEN, MISMATCH (this Java lacks what the test
 * asks for), ERROR, TIMEOUT. After a timeout or an error threads are left behind, so the program ends with 77, to be started again.
 */
public class Jcs {
    public static void main(String[] a) throws Exception {
        int k = Integer.parseInt(a[0]), n = Integer.parseInt(a[1]), from = Integer.parseInt(a[2]), count = Integer.parseInt(a[3]), ms = Integer.parseInt(a[4]);
        List<String> all = new ArrayList<>();
        for (String t : TestList.tests()) if (t.matches(a[5])) all.add(t);
        all.sort(null);
        List<String> mine = new ArrayList<>();
        for (int i = k; i < all.size(); i += n) mine.add(all.get(i));
        if (a.length > 6) {
            for (String t : mine) System.out.println(t + " " + TestList.getInfo(t).threads() + (TestList.getInfo(t).requiresFork() ? " fork" : ""));
            return;
        }
        for (int i = from; i < Math.min(mine.size(), from + count); i++) {
            System.out.println("start " + i + " " + mine.get(i));
            String line = run(TestList.getInfo(mine.get(i)), ms);
            System.out.println(line.replaceFirst(" ", " " + i + " "));
            System.out.flush();
            if (line.startsWith("TIMEOUT") || line.startsWith("ERROR")) Runtime.getRuntime().halt(77);
        }
        System.out.println("end " + mine.size());
        System.out.flush();
        Runtime.getRuntime().halt(0);
    }

    static String run(TestInfo info, int ms) throws Exception {
        ForkedTestConfig config = new ForkedTestConfig(info.generatedRunner(), ms);
        TestResult r;
        try {
            Runner<?> runner = (Runner<?>) Class.forName(info.generatedRunner()).getConstructor(ForkedTestConfig.class).newInstance(config);
            r = runner.run();
        } catch (Throwable e) {
            return "ERROR " + info.name() + " | " + e.toString().replace('\n', ' ');
        }
        if (r.status() != Status.NORMAL) {
            String why = String.join(" ", r.getMessages()).replaceAll("\\s+", " ");
            String verdict = r.status() == Status.TIMEOUT_ERROR ? "TIMEOUT" : r.status() == Status.API_MISMATCH ? "MISMATCH" : "ERROR";
            return verdict + " " + info.name() + " | " + (why.length() > 600 ? why.substring(0, 600) : why);
        }
        boolean bad = false, interesting = false;
        TreeMap<String, String> states = new TreeMap<>();
        for (String s : r.getStateKeys()) {
            StateCase match = null;
            for (StateCase c : info.cases()) if (c.matchesExactly(s)) { match = c; break; }
            if (match == null) for (StateCase c : info.cases()) if (c.matches(s)) { match = c; break; }
            Expect e = (match != null ? match : info.unmatched()).expect();
            boolean allowed = e == Expect.ACCEPTABLE || e == Expect.ACCEPTABLE_INTERESTING;
            bad |= !allowed;
            interesting |= e == Expect.ACCEPTABLE_INTERESTING;
            states.put(s, r.getCount(s) + (e == Expect.ACCEPTABLE ? "" : allowed ? "(interesting)" : "(FORBIDDEN)"));
        }
        StringBuilder b = new StringBuilder(bad ? "FORBIDDEN " : interesting ? "INTERESTING " : "ok ").append(info.name()).append(" |");
        states.forEach((s, c) -> b.append(' ').append(s.replace(" ", "")).append('=').append(c));
        return b.toString();
    }
}
