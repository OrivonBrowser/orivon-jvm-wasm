// release: 27
// timeout: 120
// args: 40 4
// Threads run the same new class for the first time, side by side: one resolves a field or a method and makes the bytecode quick, and the others find the
// quick bytecode at once. Whoever then takes the entry as it was before reads a field at the wrong place, or writes over an object's head.
// `QuickFields <classes> <threads>`: each class has 240 places where that can go wrong.
import java.lang.classfile.*;
import java.lang.constant.*;
import java.util.concurrent.atomic.*;
import static java.lang.constant.ConstantDescs.*;

public class QuickFields {
  static final int FIELDS = 120;
  static final ClassDesc[] TYPES = { CD_int, CD_long, CD_double, CD_float, CD_short, CD_byte, CD_char, CD_boolean, CD_Object };
  static final AtomicInteger ready = new AtomicInteger(), wrong = new AtomicInteger();
  static volatile Runnable body;
  static volatile int round;
  static final AtomicReferenceArray<String> told = new AtomicReferenceArray<>(5);

  public static void check(int field, boolean right) { if (!right) { int n = wrong.getAndIncrement(); if (n < 5) told.set(n, "field " + field); } }

  /** One object: run() writes and reads each field, reads each once more behind aload_0, and calls a method that cannot be overridden. */
  static byte[] make() {
    ClassDesc me = ClassDesc.of("Body"), checker = ClassDesc.of("QuickFields");
    return ClassFile.of().build(me, c -> {
      c.withFlags(ClassFile.ACC_PUBLIC).withInterfaceSymbols(ClassDesc.of("java.lang.Runnable"));
      for (int i = 0; i < FIELDS; i++) c.withField("f" + i, TYPES[i % TYPES.length], ClassFile.ACC_PUBLIC);
      c.withMethodBody(INIT_NAME, MTD_void, ClassFile.ACC_PUBLIC, b -> b.aload(0).invokespecial(CD_Object, INIT_NAME, MTD_void).return_());
      for (int i = 0; i < FIELDS; i += 4) { int n = i;
        c.withMethodBody("m" + i, MethodTypeDesc.of(CD_int, CD_int), ClassFile.ACC_PUBLIC | ClassFile.ACC_FINAL, b -> b.iload(1).loadConstant(n).iadd().ireturn()); }
      c.withMethodBody("run", MTD_void, ClassFile.ACC_PUBLIC, b -> {
        b.new_(me).dup().invokespecial(me, INIT_NAME, MTD_void).astore(1);
        for (int i = 0; i < FIELDS; i++) {
          b.aload(1); value(b, i); b.putfield(me, "f" + i, TYPES[i % TYPES.length]);
          b.aload(1); value(b, i); b.putfield(me, "f" + i, TYPES[i % TYPES.length]);
        }
        for (int i = 0; i < FIELDS; i++) test(b, me, checker, i, 1);
        for (int i = 0; i < FIELDS; i += 4) {
          b.loadConstant(i).aload(1).loadConstant(7).invokevirtual(me, "m" + i, MethodTypeDesc.of(CD_int, CD_int)).loadConstant(i + 7).isub();
          zero(b); b.invokestatic(checker, "check", MethodTypeDesc.of(CD_void, CD_int, CD_boolean));
        }
        b.aload(1).invokevirtual(me, "again", MTD_void).return_();
      });
      c.withMethodBody("again", MTD_void, ClassFile.ACC_PUBLIC, b -> { for (int i = 0; i < FIELDS; i++) test(b, me, checker, i, 0); b.return_(); });
    });
  }
  static void value(CodeBuilder b, int i) {
    switch (i % TYPES.length) {
      case 1 -> b.loadConstant(0x100000001L * (i + 1)); case 2 -> b.loadConstant(i + 0.5); case 3 -> b.loadConstant(i + 0.25f);
      case 5 -> b.loadConstant(i % 100 + 1); case 7 -> b.iconst_1(); case 8 -> b.loadConstant("object " + i); default -> b.loadConstant(i + 1000);
    }
  }
  static void zero(CodeBuilder b) { var no = b.newLabel(); var end = b.newLabel(); b.ifne(no).iconst_1().goto_(end).labelBinding(no).iconst_0().labelBinding(end); }
  static void test(CodeBuilder b, ClassDesc me, ClassDesc checker, int i, int from) {
    b.loadConstant(i).aload(from).getfield(me, "f" + i, TYPES[i % TYPES.length]); value(b, i);
    switch (i % TYPES.length) {
      case 1 -> b.lcmp(); case 2 -> b.dcmpl(); case 3 -> b.fcmpl();
      case 8 -> { var no = b.newLabel(); var end = b.newLabel(); b.if_acmpne(no).iconst_0().goto_(end).labelBinding(no).iconst_1().labelBinding(end); }
      default -> b.isub();
    }
    zero(b); b.invokestatic(checker, "check", MethodTypeDesc.of(CD_void, CD_int, CD_boolean));
  }
  static final class Loader extends ClassLoader { Class<?> define(byte[] b) { return defineClass("Body", b, 0, b.length); } Loader() { super(QuickFields.class.getClassLoader()); } }

  public static void main(String[] args) throws Exception {
    int classes = Integer.parseInt(args[0]), threads = Integer.parseInt(args[1]);
    byte[] bytes = make();
    Thread[] t = new Thread[threads];
    for (int i = 0; i < threads; i++) { t[i] = new Thread(() -> {
      for (int r = 1; r <= classes; r++) { while (round < r) Thread.onSpinWait(); body.run(); ready.incrementAndGet(); }
    }); t[i].start(); }
    for (int r = 1; r <= classes; r++) {
      ready.set(0); body = (Runnable) new Loader().define(bytes).getConstructor().newInstance(); round = r;
      while (ready.get() < threads) Thread.onSpinWait();
    }
    for (Thread x : t) x.join();
    for (int i = 0; i < 5 && told.get(i) != null; i++) System.out.println(told.get(i));
    System.out.println("wrong " + wrong);
  }
}
