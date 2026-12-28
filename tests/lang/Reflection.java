import java.lang.annotation.*;
import java.lang.reflect.*;
import java.util.*;

public class Reflection {
  @Retention(RetentionPolicy.RUNTIME) @interface Tag { String value(); int[] nums() default {1, 2}; }
  static class Target { private int secret = 42; public static String greet(String n) { return "hi " + n; } private long twice(long x) { return 2 * x; } }
  @Tag("top") static class Marked<T extends Number> { public List<T> items; }
  public static void main(String[] args) throws Exception {
    Class<?> k = Class.forName("Reflection$Target");
    Object o = k.getDeclaredConstructor().newInstance();
    Field f = k.getDeclaredField("secret"); f.setAccessible(true); System.out.println(f.get(o)); f.setInt(o, 7); System.out.println(f.get(o));
    System.out.println(k.getMethod("greet", String.class).invoke(null, "bob"));
    Method m = k.getDeclaredMethod("twice", long.class); m.setAccessible(true); System.out.println(m.invoke(o, 21L) + " " + Modifier.toString(m.getModifiers()));
    Method[] ms = k.getDeclaredMethods(); Arrays.sort(ms, Comparator.comparing(Method::getName));
    for (Method x : ms) System.out.println(x.getName() + " " + Arrays.toString(x.getParameterTypes()));
    Tag t = Marked.class.getAnnotation(Tag.class); System.out.println(t.value() + Arrays.toString(t.nums()));
    System.out.println(Marked.class.getField("items").getGenericType());
    System.out.println(Marked.class.getTypeParameters()[0].getBounds()[0]);
    try { k.getMethod("nope"); } catch (NoSuchMethodException e) { System.out.println("no such"); }
    try { Object bad = k.getMethod("greet", String.class).invoke(null, 1); } catch (IllegalArgumentException e) { System.out.println("iae"); }
    Object arr = Array.newInstance(int.class, 3); Array.setInt(arr, 1, 9); System.out.println(Array.getInt(arr, 1) + " " + arr.getClass().getSimpleName());
    System.out.println(ClassLoader.getSystemClassLoader().loadClass("java.util.ArrayDeque").getModule().getName());
    System.out.println(Reflection.class.getNestMembers().length + " " + Target.class.getEnclosingClass().getSimpleName());
  }
}
