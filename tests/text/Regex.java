import java.util.*;
import java.util.regex.*;

public class Regex {
  public static void main(String[] args) {
    Matcher m = Pattern.compile("(?<year>\\d{4})-(?<mon>\\d\\d)").matcher("a 2024-03 b 1999-12"); while (m.find()) System.out.println(m.group("year") + "/" + m.group(2) + "@" + m.start());
    System.out.println("a1b22c333".split("\\d+").length + " " + "aaa".replaceAll("a*?", "-") + " " + "Hello World".replaceAll("(\\w+) (\\w+)", "$2 $1"));
    System.out.println(Pattern.compile("^\\p{IsGreek}+$", Pattern.UNICODE_CHARACTER_CLASS).matcher("\u03b1\u03b2").matches() + " " + Pattern.compile("STRASSE|\u00e9", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE).matcher("\u00c9").matches());
    System.out.println(Pattern.compile("x(?=y)").matcher("xz xy").results().map(r -> "" + r.start()).toList());
    System.out.println(Pattern.compile("(a|b|c)*d").matcher("abc".repeat(300) + "d").matches());
    System.out.println(new Scanner("12 apples 3.5 true").useLocale(Locale.US).nextInt());
    StringTokenizer t = new StringTokenizer("a,b,,c", ","); System.out.println(t.countTokens());
    System.out.println("""
        a text block
          indented \
        joined""");
  }
}
