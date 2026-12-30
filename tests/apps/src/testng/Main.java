import org.testng.annotations.*;
import org.testng.TestNG;
import static org.testng.Assert.*;
public class Main {
    public static void main(String[] args) {
        var l = new org.testng.TestListenerAdapter();
        var t = new TestNG(false); t.setTestClasses(new Class[] {T.class}); t.addListener(l); t.run();
        System.out.println(l.getPassedTests().size() + " " + l.getFailedTests().size() + " " + l.getSkippedTests().size());
    }
}

// Top level: TestNG reads a dependency's class name as a pattern, which the `$` of a nested class's name breaks.
class T {
    @DataProvider(parallel = true) public Object[][] d() { var r = new Object[200][]; for (int i = 0; i < 200; i++) r[i] = new Object[] {i}; return r; }
    @Test(dataProvider = "d") public void square(int i) { assertTrue(Math.sqrt((long) i * i) == i); }
    @Test public void fails() { assertEquals("a", "b"); }
    @Test(dependsOnMethods = "fails") public void skipped() {}
    @Test(expectedExceptions = ArithmeticException.class) public void boom() { int x = 1 / 0; }
    @Test(timeOut = 30000) public void timed() throws Exception { Thread.sleep(10); }
}
