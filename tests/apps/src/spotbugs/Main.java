import edu.umd.cs.findbugs.*;
public class Main {
    public static void main(String[] a) throws Exception {
        System.out.println(javax.tools.ToolProvider.getSystemJavaCompiler().run(null, null, null, "-d", "out", "-nowarn", "-g", "Sample.java"));
        var project = new Project();
        project.addFile("out");
        var found = new java.util.ArrayList<String>();
        var reporter = new BugCollectionBugReporter(project);
        reporter.setPriorityThreshold(Priorities.LOW_PRIORITY);
        reporter.setOutputStream(new java.io.PrintWriter(java.io.Writer.nullWriter()) instanceof java.io.PrintWriter ? new java.io.PrintStream(java.io.OutputStream.nullOutputStream()) : null);
        var engine = new FindBugs2();
        engine.setProject(project);
        engine.setBugReporter(reporter);
        engine.setDetectorFactoryCollection(DetectorFactoryCollection.instance());
        engine.setUserPreferences(edu.umd.cs.findbugs.config.UserPreferences.createDefaultUserPreferences());
        engine.execute();
        reporter.getBugCollection().forEach(b -> found.add(b.getType() + " " + b.getPrimarySourceLineAnnotation().getStartLine()));
        java.util.Collections.sort(found);
        found.forEach(System.out::println);
        System.exit(0);
    }
}
