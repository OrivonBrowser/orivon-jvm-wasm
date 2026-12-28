import java.text.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

public class Locales {
  public static void main(String[] args) {
    System.out.println(Locale.getDefault() + " " + TimeZone.getDefault().getID());
    ZonedDateTime t = ZonedDateTime.of(2024, 3, 5, 14, 7, 9, 0, ZoneId.of("Europe/Rome"));
    for (String tag : new String[] {"en-US", "it-IT", "de-DE", "fr-FR", "ja-JP", "ar-EG", "zh-CN", "ru-RU", "hi-IN"}) {
      Locale l = Locale.forLanguageTag(tag);
      System.out.println(tag + " | " + DateTimeFormatter.ofLocalizedDateTime(FormatStyle.FULL, FormatStyle.MEDIUM).withLocale(l).format(t.withZoneSameInstant(ZoneId.of("UTC")).toLocalDateTime().atZone(ZoneId.of("UTC"))) + " | " + NumberFormat.getCurrencyInstance(l).format(-1234567.891) + " | " + NumberFormat.getPercentInstance(l).format(0.42) + " | " + l.getDisplayName(l));
    }
    System.out.println(NumberFormat.getCompactNumberInstance(Locale.US, NumberFormat.Style.LONG).format(1_234_567));
    System.out.println(new DecimalFormat("#,##0.000;(#)", DecimalFormatSymbols.getInstance(Locale.ITALY)).format(-9876.5));
    System.out.println(MessageFormat.format("{0} has {1,choice,0#no files|1#one file|1<{1,number} files}", "d", 3));
    System.out.println(String.format(Locale.GERMANY, "%,.2f", 1e6));
    System.out.println(Currency.getInstance("CHF").getDisplayName(Locale.FRANCE));
  }
}
