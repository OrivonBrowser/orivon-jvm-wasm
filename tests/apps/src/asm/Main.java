import org.objectweb.asm.*;
import static org.objectweb.asm.Opcodes.*;
import java.util.function.IntUnaryOperator;
public class Main {
    static final class L extends ClassLoader { Class<?> def(String n, byte[] b) { return defineClass(n, b, 0, b.length); } }
    public static void main(String[] a) throws Exception {
        long total = 0;
        for (int c = 0; c < 200; c++) {
            var cw = new ClassWriter(ClassWriter.COMPUTE_FRAMES);
            cw.visit(V17, ACC_PUBLIC, "G" + c, null, "java/lang/Object", new String[] {"java/util/function/IntUnaryOperator"});
            var m = cw.visitMethod(ACC_PUBLIC, "<init>", "()V", null, null); m.visitCode(); m.visitVarInsn(ALOAD, 0); m.visitMethodInsn(INVOKESPECIAL, "java/lang/Object", "<init>", "()V", false); m.visitInsn(RETURN); m.visitMaxs(0, 0);
            m = cw.visitMethod(ACC_PUBLIC, "applyAsInt", "(I)I", null, null); m.visitCode();
            m.visitInsn(ICONST_0); m.visitVarInsn(ISTORE, 2); m.visitInsn(ICONST_0); m.visitVarInsn(ISTORE, 3);
            var top = new Label(); var end = new Label();
            m.visitLabel(top); m.visitVarInsn(ILOAD, 3); m.visitVarInsn(ILOAD, 1); m.visitJumpInsn(IF_ICMPGE, end);
            m.visitVarInsn(ILOAD, 2); m.visitVarInsn(ILOAD, 3); m.visitLdcInsn(c + 1); m.visitInsn(IMUL); m.visitInsn(IADD); m.visitVarInsn(ISTORE, 2);
            m.visitIincInsn(3, 1); m.visitJumpInsn(GOTO, top); m.visitLabel(end); m.visitVarInsn(ILOAD, 2); m.visitInsn(IRETURN); m.visitMaxs(0, 0);
            var op = (IntUnaryOperator) new L().def("G" + c, cw.toByteArray()).getConstructor().newInstance();
            for (int i = 0; i < 300; i++) total += op.applyAsInt(i);
        }
        System.out.println(total);
        int[] insns = {0, 0};
        try (var s = java.nio.file.Files.walk(java.nio.file.FileSystems.getFileSystem(java.net.URI.create("jrt:/")).getPath("modules/java.base/java/util"))) {
            for (var p : s.filter(x -> x.toString().endsWith(".class")).toList()) {
                var cw = new ClassWriter(0);
                new ClassReader(java.nio.file.Files.readAllBytes(p)).accept(new ClassVisitor(ASM9, cw) {
                    public MethodVisitor visitMethod(int ac, String n, String d, String sig, String[] ex) { insns[0]++; return new MethodVisitor(ASM9, super.visitMethod(ac, n, d, sig, ex)) { public void visitMethodInsn(int op, String o, String n2, String d2, boolean i) { insns[1]++; super.visitMethodInsn(op, o, n2, d2, i); } }; }
                }, 0);
            }
        }
        System.out.println(insns[0] + " " + insns[1]);
    }
}
