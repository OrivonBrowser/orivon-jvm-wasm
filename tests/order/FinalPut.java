// vm: -XX:+IgnoreUnrecognizedVMOptions -XX:+UnlockDiagnosticVMOptions -XX:+WasmWeakMemory
// release: 27
// A class whose final field another method than a constructor writes too. The interpreter makes the constructor's putfield quick
// after its first run, but the VM never marks that field as resolved for writing: each other write must throw. Whoever waits
// for that mark, as a processor that orders memory weakly needs it for other fields, waits for ever.
import java.lang.classfile.ClassFile;
import java.lang.constant.*;
import java.lang.invoke.MethodHandles;

public class FinalPut {
    public interface Again { Object get(); void again(Object to); }

    static byte[] made(String name, ClassDesc type) {
        ClassDesc self = ClassDesc.of(name), again = ClassDesc.of("FinalPut$Again");
        return ClassFile.of().build(self, c -> c
            .withSuperclass(ConstantDescs.CD_Object).withInterfaceSymbols(again).withFlags(ClassFile.ACC_PUBLIC)
            .withField("f", type, ClassFile.ACC_FINAL)
            .withMethodBody("<init>", MethodTypeDesc.of(ConstantDescs.CD_void, ConstantDescs.CD_Object), ClassFile.ACC_PUBLIC, b -> {
                b.aload(0).invokespecial(ConstantDescs.CD_Object, "<init>", ConstantDescs.MTD_void);
                unbox(b.aload(0).aload(1), type).putfield(self, "f", type).return_(); })
            .withMethodBody("get", MethodTypeDesc.of(ConstantDescs.CD_Object), ClassFile.ACC_PUBLIC, b -> {
                b.aload(0).getfield(self, "f", type);
                if (type.isPrimitive()) b.invokestatic(box(type), "valueOf", MethodTypeDesc.of(box(type), type));
                b.areturn(); })
            .withMethodBody("again", MethodTypeDesc.of(ConstantDescs.CD_void, ConstantDescs.CD_Object), ClassFile.ACC_PUBLIC, b ->
                unbox(b.aload(0).aload(1), type).putfield(self, "f", type).return_()));
    }

    static ClassDesc box(ClassDesc type) {
        return ClassDesc.of("java.lang." + switch (type.displayName()) {
            case "int" -> "Integer"; case "char" -> "Character"; default -> Character.toUpperCase(type.displayName().charAt(0)) + type.displayName().substring(1); });
    }

    static java.lang.classfile.CodeBuilder unbox(java.lang.classfile.CodeBuilder b, ClassDesc type) {
        if (!type.isPrimitive()) return b.checkcast(type);
        return b.checkcast(box(type)).invokevirtual(box(type), type.displayName() + "Value", MethodTypeDesc.of(type));
    }

    public static void main(String[] args) throws Throwable {
        Object[] values = { "text", 7, 8L, 1.5f, 2.5, 'c', (short) 9, (byte) 3, true };
        for (Object value : values) {
            ClassDesc type = value instanceof String ? ConstantDescs.CD_String
                : java.lang.invoke.MethodType.methodType(value.getClass()).unwrap().returnType().describeConstable().orElseThrow();
            Class<?> made = MethodHandles.lookup().defineClass(made("Made" + type.displayName(), type));
            var constructor = made.getConstructor(Object.class);
            Again last = null;
            for (int i = 0; i < 5; i++) last = (Again) constructor.newInstance(value);
            String thrown = "";
            for (int i = 0; i < 3; i++)
                try { last.again(value); thrown += " nothing"; } catch (IllegalAccessError e) { thrown += " IllegalAccessError"; }
            for (int i = 0; i < 5000; i++) last = (Again) constructor.newInstance(value);
            System.out.println(type.displayName() + " " + last.get() + thrown);
        }
    }
}
