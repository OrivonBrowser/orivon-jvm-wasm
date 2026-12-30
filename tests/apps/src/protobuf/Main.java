import com.google.protobuf.*;
import com.google.protobuf.DescriptorProtos.*;
import com.google.protobuf.util.JsonFormat;
public class Main {
    public static void main(String[] a) throws Exception {
        var msg = DescriptorProto.newBuilder().setName("P")
            .addField(FieldDescriptorProto.newBuilder().setName("id").setNumber(1).setType(FieldDescriptorProto.Type.TYPE_INT64).setLabel(FieldDescriptorProto.Label.LABEL_OPTIONAL))
            .addField(FieldDescriptorProto.newBuilder().setName("name").setNumber(2).setType(FieldDescriptorProto.Type.TYPE_STRING).setLabel(FieldDescriptorProto.Label.LABEL_OPTIONAL))
            .addField(FieldDescriptorProto.newBuilder().setName("v").setNumber(3).setType(FieldDescriptorProto.Type.TYPE_DOUBLE).setLabel(FieldDescriptorProto.Label.LABEL_REPEATED));
        var fd = Descriptors.FileDescriptor.buildFrom(FileDescriptorProto.newBuilder().setName("p.proto").setSyntax("proto3").addMessageType(msg).build(), new Descriptors.FileDescriptor[0]);
        var d = fd.findMessageTypeByName("P");
        var out = new java.io.ByteArrayOutputStream();
        for (int i = 0; i < 20000; i++) {
            var m = DynamicMessage.newBuilder(d).setField(d.findFieldByNumber(1), (long) i * i).setField(d.findFieldByNumber(2), "n" + i);
            for (int k = 0; k < i % 5; k++) m.addRepeatedField(d.findFieldByNumber(3), k * 0.5);
            m.build().writeDelimitedTo(out);
        }
        var in = new java.io.ByteArrayInputStream(out.toByteArray());
        long sum = 0; int n = 0; DynamicMessage last = null;
        while (in.available() > 0) { var b = DynamicMessage.newBuilder(d); b.mergeDelimitedFrom(in); last = b.build(); sum += (long) last.getField(d.findFieldByNumber(1)); n++; }
        System.out.println(out.size() + " " + n + " " + sum + " " + JsonFormat.printer().omittingInsignificantWhitespace().print(last));
    }
}
