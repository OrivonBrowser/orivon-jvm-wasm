// timeout: 90
import java.text.*;
import java.time.*;
import java.time.format.*;
import java.util.*;

// The zone database and the default zone the environment names.
public class Zone {
  public static void main(String[] args) {
    System.out.println(TimeZone.getDefault().getID() + " " + ZoneId.systemDefault());
    System.out.println(ZoneId.getAvailableZoneIds().size() > 500);
    Instant at = Instant.parse("2026-07-01T12:00:00Z");
    for (String z : new String[] {"Europe/Rome", "America/New_York", "Asia/Kolkata", "Australia/Lord_Howe"}) System.out.println(ZonedDateTime.ofInstant(at, ZoneId.of(z)));
    System.out.println(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.LONG).withLocale(Locale.ITALY).withZone(ZoneId.of("Europe/Rome")).format(at));
    System.out.println(NumberFormat.getCurrencyInstance(Locale.GERMANY).format(1234.5) + " " + Locale.getDefault() + " " + java.nio.charset.Charset.defaultCharset() + " " + System.getProperty("file.encoding") + " " + System.getProperty("native.encoding") + " " + System.getProperty("sun.jnu.encoding"));
    Calendar c = new GregorianCalendar(2026, 0, 1); System.out.println(c.getTimeInMillis());
  }
}
