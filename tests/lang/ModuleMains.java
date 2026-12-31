// A module of the JDK that is a program of its own names its class: `java -m jdk.httpserver` starts it.
import java.lang.module.ModuleFinder;
import java.util.List;

public class ModuleMains {
    public static void main(String[] args) {
        for (String name : List.of("java.base", "jdk.compiler", "jdk.httpserver", "jdk.jartool", "jdk.jfr", "jdk.jshell", "jdk.jstatd"))
            System.out.println(name + " " + ModuleFinder.ofSystem().find(name).orElseThrow().descriptor().mainClass().orElse("-"));
    }
}
