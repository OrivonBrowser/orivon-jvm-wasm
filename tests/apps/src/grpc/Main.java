import io.grpc.*;
import io.grpc.stub.*;
import java.io.*;
import java.util.concurrent.TimeUnit;
public class Main {
    static final MethodDescriptor.Marshaller<String> S = new MethodDescriptor.Marshaller<>() {
        public InputStream stream(String v) { return new ByteArrayInputStream(v.getBytes()); }
        public String parse(InputStream in) { try { return new String(in.readAllBytes()); } catch (IOException e) { throw new UncheckedIOException(e); } }
    };
    static MethodDescriptor<String, String> m(String n, MethodDescriptor.MethodType t) { return MethodDescriptor.<String, String>newBuilder().setType(t).setFullMethodName("t.S/" + n).setRequestMarshaller(S).setResponseMarshaller(S).build(); }
    public static void main(String[] a) throws Exception {
        var one = m("one", MethodDescriptor.MethodType.UNARY);
        var many = m("many", MethodDescriptor.MethodType.SERVER_STREAMING);
        var svc = ServerServiceDefinition.builder("t.S")
            .addMethod(one, ServerCalls.asyncUnaryCall((q, o) -> { o.onNext("echo " + q); o.onCompleted(); }))
            .addMethod(many, ServerCalls.asyncServerStreamingCall((q, o) -> { for (int i = 0; i < 200; i++) o.onNext(q + i); o.onCompleted(); })).build();
        var server = ServerBuilder.forPort(0).addService(svc).build().start();
        var ch = ManagedChannelBuilder.forAddress("127.0.0.1", server.getPort()).usePlaintext().build();
        for (int i = 0; i < 100; i++) { var r = ClientCalls.blockingUnaryCall(ch, one, CallOptions.DEFAULT, "n" + i); if (i % 33 == 0) System.out.println(r); }
        var it = ClientCalls.blockingServerStreamingCall(ch, many, CallOptions.DEFAULT, "s");
        int n = 0; String last = null; while (it.hasNext()) { last = it.next(); n++; }
        System.out.println(n + " " + last);
        ch.shutdownNow().awaitTermination(10, TimeUnit.SECONDS);
        server.shutdownNow().awaitTermination(10, TimeUnit.SECONDS);
    }
}
