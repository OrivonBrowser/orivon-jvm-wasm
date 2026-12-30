import java.lang.classfile.*;
import java.lang.classfile.instruction.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.*;

/** Opcodes <cases.zip>: which instructions the cases' bodies hold, by how many cases; and first those that none does. */
public class Opcodes {
  public static void main(String[] args) throws Exception {
    Map<Opcode, Set<String>> seen = new EnumMap<>(Opcode.class);
    try (ZipFile z = new ZipFile(args[0])) {
      for (var e : Collections.list(z.entries())) {
        if (!e.getName().startsWith("b/")) continue;
        ClassModel m = ClassFile.of().parse(z.getInputStream(e).readAllBytes());
        String name = e.getName().substring(2).replaceAll("[$.].*", "");
        for (MethodModel x : m.methods()) if (!x.methodName().stringValue().matches("[bcl]\\d+v|run|caller|<init>")) x.code().ifPresent(c -> {
          // What the library's reader cannot read (a tableswitch up to MAX_VALUE) is a tableswitch.
          try { for (CodeElement i : c) if (i instanceof Instruction n) seen.computeIfAbsent(n.opcode(), k -> new TreeSet<>()).add(name); } catch (IllegalArgumentException y) { seen.computeIfAbsent(Opcode.TABLESWITCH, k -> new TreeSet<>()).add(name); }
        });
      }
    }
    List<Opcode> none = new ArrayList<>(List.of(Opcode.values())); none.removeAll(seen.keySet());
    System.out.println(seen.size() + " of " + Opcode.values().length + " instructions, none of: " + none);
    StringBuilder b = new StringBuilder(); seen.forEach((o, s) -> b.append(o.name().toLowerCase()).append(' ').append(s.size()).append(", ")); System.out.println(b);
  }
}
