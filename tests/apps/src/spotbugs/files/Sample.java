import java.util.*;
import java.io.*;
public class Sample {
    static int COUNT;
    private String unused = "x";
    public boolean equals(Sample other) { return this == other; }
    public void read(String f) {
        try { InputStream in = new FileInputStream(f); in.read(); } catch (Exception e) { }
    }
    public String cmp(String a, String b) { if (a == b) return null; int[] x = new int[2]; String s = ""; for (int i = 0; i < 10; i++) s += i; return s + x; }
    public int shift(int v) { Integer boxed = new Integer(v); v = v; return boxed << 40; }
    public void dead() { String s = null; s.length(); }
    public List getList() { ArrayList list = new ArrayList(); Collections.emptyList().add(null); return list; }
}
