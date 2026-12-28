import java.io.*;
import java.util.*;

public class OldFiles {
  record P(String n, int a, List<String> t) implements Serializable {}
  public static void main(String[] args) throws Exception {
    File d = new File("old"); System.out.println(d.mkdir() + " " + d.mkdir()); File f = new File(d, "r");
    try (RandomAccessFile r = new RandomAccessFile(f, "rw")) {
      r.writeInt(7); r.writeDouble(2.5); r.writeUTF("hey"); System.out.println(r.getFilePointer() + " " + r.length());
      r.seek(0); System.out.println(r.readInt() + " " + r.readDouble() + " " + r.readUTF()); r.seek(100); r.write(1); System.out.println(r.length()); r.setLength(4); System.out.println(r.length() + " " + r.read());
    }
    try (ObjectOutputStream o = new ObjectOutputStream(new FileOutputStream(f))) { o.writeObject(new P("x", 1, new ArrayList<>(List.of("a")))); }
    try (ObjectInputStream i = new ObjectInputStream(new FileInputStream(f))) { System.out.println(i.readObject()); }
    System.out.println(f.renameTo(new File(d, "s")) + " " + f.exists() + " " + Arrays.toString(d.list()) + " " + d.listFiles().length + " " + d.delete());
    System.out.println(new File(d, "s").delete() + " " + d.delete() + " " + new File("a/./b").getPath() + " " + File.separator + File.pathSeparator);
    File t = File.createTempFile("pre", ".suf"); System.out.println(t.exists() + " " + t.getName().startsWith("pre") + " " + t.getName().endsWith(".suf")); t.deleteOnExit();
    System.out.println(new File("x").getAbsolutePath().equals(new File(System.getProperty("user.dir"), "x").getPath()));
    try { new FileInputStream("missing"); } catch (FileNotFoundException e) { System.out.println(e.getMessage()); }
    try { new FileInputStream(new File(".")); } catch (FileNotFoundException e) { System.out.println(e.getMessage()); }
  }
}
