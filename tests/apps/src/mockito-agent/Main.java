import static org.mockito.Mockito.*;
public class Main {
    public static class Repo { public String find(int i) { return "real" + i; } public void save(String s) { } }
    public static final class Fin { public int v() { return 1; } }
    public static void main(String[] a) {
        long t0 = System.nanoTime();
        System.out.println(work());
        long t1 = System.nanoTime();
        var r = mock(Repo.class);
        when(r.find(anyInt())).thenAnswer(i -> "mock" + i.getArgument(0));
        System.out.println(r.find(3)); r.save("x"); verify(r).save("x"); verify(r, never()).save("y");
        var f = mock(Fin.class); when(f.v()).thenReturn(9); System.out.println(f.v());
        for (int i = 0; i < 2000; i++) r.find(i);
        verify(r, times(2001)).find(anyInt());
        long t2 = System.nanoTime();
        System.out.println(work());
        System.err.println("work before mocking " + (t1 - t0) / 1000000 + " ms, after " + (System.nanoTime() - t2) / 1000000 + " ms");
    }
    static long work() { long s = 0; for (int k = 0; k < 500; k++) s += spin(k); return s; }
    static long spin(int k) { long s = k; for (int i = 0; i < 40000; i++) s = s * 31 + i; return s; }
}
