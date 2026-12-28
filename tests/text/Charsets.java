import java.nio.charset.*;
import java.util.*;

public class Charsets {
  public static void main(String[] args) throws Exception {
    String s = "A\u00e9\u00df\u4e16\ud83d\ude00\u20ac";
    for (String n : new String[] {"UTF-8", "UTF-16", "UTF-16LE", "UTF-32", "ISO-8859-1", "windows-1252", "US-ASCII", "Shift_JIS", "GB18030", "Big5", "EUC-KR", "IBM037", "KOI8-R"}) {
      byte[] b = s.getBytes(Charset.forName(n)); System.out.println(n + " " + HexFormat.of().formatHex(b) + " " + new String(b, n).equals(s));
    }
    System.out.println(Charset.defaultCharset() + " " + (Charset.availableCharsets().size() > 100));
    System.out.println(s.length() + " " + s.codePointCount(0, s.length()) + " " + s.codePointAt(4));
    var d = StandardCharsets.UTF_8.newDecoder(); try { d.decode(java.nio.ByteBuffer.wrap(new byte[] {(byte) 0xff})); } catch (MalformedInputException e) { System.out.println("malformed " + e.getInputLength()); }
    System.out.println("I".toLowerCase(Locale.forLanguageTag("tr")).codePointAt(0) + " " + "stra\u00dfe".toUpperCase(Locale.ROOT) + " " + Character.getName(0x20ac) + " " + Character.isLetter('\u4e16'));
    System.out.println(java.text.Normalizer.normalize("e\u0301", java.text.Normalizer.Form.NFC).length() + " " + java.net.IDN.toASCII("b\u00fccher.de"));
  }
}
