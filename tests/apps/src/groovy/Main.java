import groovy.lang.*;
public class Main {
    public static void main(String[] a) {
        GroovyShell sh = new GroovyShell();
        String script = String.join("\n",
            "def fib; fib = { n -> n < 2 ? n : fib(n-1) + fib(n-2) }.memoize()",
            "println fib(80L)",
            "println((1..10000).collect{ it * it }.sum())",
            "class P { String n; int age }",
            "def ps = (0..<500).collect { new P(n: \"p$it\", age: it % 71) }",
            "println ps.groupBy { it.age % 5 }.collectEntries { k, v -> [k, v.sum { it.age }] }",
            "println ps.sort { -it.age }.take(3)*.n",
            "def b = new StringBuilder(); 3.times { b << \"x$it \" }; println b.toString().trim()",
            "println new groovy.text.SimpleTemplateEngine().createTemplate('hi ${name}').make(name: 'you')",
            "Integer.metaClass.twice = { delegate * 2 }; println 21.twice()",
            "@groovy.transform.CompileStatic int s(int n) { int t = 0; for (int i = 0; i < n; i++) t += i; t }",
            "println s(100000)");
        sh.evaluate(script);
    }
}
