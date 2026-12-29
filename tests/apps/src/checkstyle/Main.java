public class Main {
    public static void main(String[] a) throws Exception {
        var t = new com.puppycrawl.tools.checkstyle.Checker();
        t.setModuleClassLoader(Main.class.getClassLoader());
        var cfg = com.puppycrawl.tools.checkstyle.ConfigurationLoader.loadConfiguration("/sun_checks.xml", new com.puppycrawl.tools.checkstyle.PropertiesExpander(new java.util.Properties()));
        t.configure(cfg);
        var out = new java.io.ByteArrayOutputStream();
        t.addListener(new com.puppycrawl.tools.checkstyle.DefaultLogger(out, com.puppycrawl.tools.checkstyle.api.AutomaticBean.OutputStreamOptions.NONE));
        System.out.println(t.process(java.util.List.of(new java.io.File("Sample.java").getAbsoluteFile())));
        out.toString().lines().map(l -> l.replaceAll("\\S*Sample.java", "Sample.java")).forEach(System.out::println);
        t.destroy();
    }
}
