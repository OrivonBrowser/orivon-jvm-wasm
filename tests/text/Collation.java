import java.text.*;
import java.util.*;

public class Collation {
  public static void main(String[] args) {
    List<String> w = new ArrayList<>(List.of("z\u00fcrich", "Zurich", "apple", "\u00c4pfel", "\u00f6l", "oz", "cote", "c\u00f4t\u00e9", "c\u00f4te", "cot\u00e9", "ch", "d"));
    for (String tag : new String[] {"en-US", "de-DE", "sv-SE", "fr-CA", "cs-CZ"}) { w.sort(Collator.getInstance(Locale.forLanguageTag(tag))::compare); System.out.println(tag + " " + w); }
    Collator c = Collator.getInstance(Locale.US); c.setStrength(Collator.PRIMARY); System.out.println(c.compare("a", "A") + " " + c.compare("e", "\u00e9"));
    BreakIterator b = BreakIterator.getWordInstance(Locale.US); b.setText("Two words, then."); int n = 0; for (int a = b.first(); b.next() != BreakIterator.DONE;) n++; System.out.println(n);
  }
}
