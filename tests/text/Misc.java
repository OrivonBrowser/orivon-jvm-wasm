import java.io.*;
import java.util.*;
import java.util.logging.*;
import java.util.prefs.Preferences;

public class Misc {
  public static void main(String[] args) throws Exception {
    Properties p = new Properties(); p.load(new StringReader("a=1\n# c\nb = two words\nc=\\u00e9")); System.out.println(new TreeMap<>(p));
    Logger l = Logger.getLogger("t"); l.setUseParentHandlers(false); Handler h = new StreamHandler(System.out, new SimpleFormatter() { public String format(LogRecord r) { return r.getLevel() + " " + formatMessage(r) + " " + r.getSourceMethodName() + "\n"; } }); l.addHandler(h); l.log(Level.INFO, "n={0}", 5); l.fine("hidden"); l.warning("w"); h.flush();
    System.out.println(System.getProperty("java.specification.version") + " " + System.getProperty("file.encoding") + " " + System.getProperty("file.separator") + System.getProperty("line.separator").length());
    System.out.println(System.getProperty("os.name").length() > 0);
    System.out.println(Runtime.version().feature());
    System.out.println(System.getenv("LANG") + " " + System.getenv().containsKey("HOME") + " " + (System.getProperty("user.home") != null) + " " + (System.getProperty("user.name") != null));
  }
}
