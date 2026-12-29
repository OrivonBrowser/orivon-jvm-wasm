import net.sourceforge.pmd.*;
import net.sourceforge.pmd.lang.java.JavaLanguageModule;
public class Main {
    public static void main(String[] a) throws Exception {
        var c = new PMDConfiguration();
        c.setDefaultLanguageVersion(JavaLanguageModule.getInstance().getDefaultVersion());
        c.addInputPath(java.nio.file.Path.of("Sample.java"));
        c.addRuleSet("category/java/errorprone.xml");
        c.addRuleSet("category/java/bestpractices.xml");
        c.addRuleSet("category/java/performance.xml");
        c.setIgnoreIncrementalAnalysis(true);
        c.setThreads(2);
        try (var p = PmdAnalysis.create(c)) {
            var r = p.performAnalysisAndCollectReport();
            r.getViolations().stream().map(v -> v.getBeginLine() + " " + v.getRule().getName()).sorted().forEach(System.out::println);
            System.out.println(r.getProcessingErrors().size() + " errors");
        }
    }
}
