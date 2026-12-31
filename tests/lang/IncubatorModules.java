// An incubating module is not among the modules a program gets unasked: who wants it says --add-modules.
public class IncubatorModules {
    public static void main(String[] args) {
        ModuleLayer.boot().modules().stream().map(Module::getName).filter(n -> n.startsWith("jdk.incubator")).sorted().forEach(System.out::println);
        System.out.println("vector there " + ModuleLayer.boot().findModule("jdk.incubator.vector").isPresent());
    }
}
