// stdin: Streams.stdin
import java.io.*;
import java.util.*;

public class Streams {
  public static void main(String[] args) throws Exception {
    BufferedReader in = new BufferedReader(new InputStreamReader(System.in));
    System.out.println(in.readLine()); System.out.println(in.lines().mapToInt(Integer::parseInt).sum());
    System.err.println("to stderr");
    PrintStream p = new PrintStream(new FileOutputStream(FileDescriptor.out), false, "UTF-8"); p.println("by descriptor \u2713"); p.flush();
    System.out.print("a"); System.out.write('b'); System.out.println("c");
  }
}
