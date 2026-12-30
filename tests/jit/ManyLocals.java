// release: 24
// vm: -Xss8m
import java.lang.classfile.ClassFile;
import java.lang.constant.*;
import java.lang.invoke.*;

/** One method with as many locals as a class file may name (65,535), called once from main: its frame takes 256 KB of the 8 MB there are. */
public class ManyLocals {
  public static void main(String[] a) throws Throwable {
    for (int locals : new int[] {1000, 10000, 20000, 30000, 40000, 65535}) {
      ClassDesc me = ClassDesc.of("Big" + locals);
      byte[] b = ClassFile.of().build(me, c -> c.withMethodBody("f", MethodTypeDesc.of(ConstantDescs.CD_int, ConstantDescs.CD_int), ClassFile.ACC_STATIC,
        m -> m.iload(0).istore(locals - 1).iinc(locals - 1, 1).iload(locals - 1).ireturn()));
      MethodHandles.Lookup l = MethodHandles.lookup().defineHiddenClass(b, true);
      MethodHandle f = l.findStatic(l.lookupClass(), "f", MethodType.methodType(int.class, int.class));
      String answer;
      try { answer = "" + (int) f.invokeExact(41); } catch (StackOverflowError e) { answer = "StackOverflowError"; }
      System.out.println(locals + " locals: " + answer);
    }
  }
}
