import java.time.*;
import java.time.format.*;
import java.time.temporal.*;
import java.util.*;
import java.text.SimpleDateFormat;

public class Dates {
  public static void main(String[] args) {
    Instant i = Instant.ofEpochSecond(1_700_000_000, 123_456_789); System.out.println(i + " " + i.plus(40, ChronoUnit.DAYS) + " " + Duration.between(Instant.EPOCH, i).toDays());
    for (String z : new String[] {"UTC", "Europe/London", "America/Sao_Paulo", "Asia/Kolkata", "Australia/Lord_Howe", "Pacific/Chatham"}) System.out.println(z + " " + i.atZone(ZoneId.of(z)));
    ZonedDateTime gap = ZonedDateTime.of(2024, 3, 31, 2, 30, 0, 0, ZoneId.of("Europe/Rome")); System.out.println(gap);
    System.out.println(LocalDate.of(2024, 1, 31).plusMonths(1) + " " + LocalDate.of(2024, 7, 14).getDayOfWeek() + " " + Period.between(LocalDate.of(2000, 1, 1), LocalDate.of(2024, 3, 15)) + " " + Year.isLeap(1900) + " " + LocalDate.of(2024, 12, 30).get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
    System.out.println(OffsetDateTime.parse("2020-05-06T07:08:09+05:30").toInstant() + " " + DateTimeFormatter.RFC_1123_DATE_TIME.format(i.atZone(ZoneOffset.UTC)) + " " + Duration.parse("P1DT2H3.5S"));
    SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss zzz", Locale.US); f.setTimeZone(TimeZone.getTimeZone("Asia/Tokyo")); System.out.println(f.format(new Date(0)));
    Calendar c = new GregorianCalendar(TimeZone.getTimeZone("UTC")); c.setTimeInMillis(0); c.add(Calendar.DATE, -1); System.out.println(c.get(Calendar.YEAR) + " " + c.get(Calendar.DAY_OF_YEAR));
    System.out.println(Math.abs(System.currentTimeMillis() - Instant.now().toEpochMilli()) < 5000);
    System.out.println(Instant.now().getEpochSecond() > 1_700_000_000);
  }
}
