// needs: network
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.concurrent.*;

public class Asynchronous {
  public static void main(String[] args) throws Exception {
    try (AsynchronousServerSocketChannel ss = AsynchronousServerSocketChannel.open().bind(new InetSocketAddress("127.0.0.1", 0)); AsynchronousSocketChannel c = AsynchronousSocketChannel.open()) {
      Future<AsynchronousSocketChannel> a = ss.accept(); c.connect(ss.getLocalAddress()).get(10, TimeUnit.SECONDS);
      try (AsynchronousSocketChannel s = a.get(10, TimeUnit.SECONDS)) {
        CompletableFuture<String> got = new CompletableFuture<>(); ByteBuffer in = ByteBuffer.allocate(100);
        s.read(in, 10, TimeUnit.SECONDS, "tag", new CompletionHandler<Integer, String>() { public void completed(Integer n, String at) { got.complete(at + " " + n + " " + new String(in.array(), 0, n, StandardCharsets.UTF_8)); } public void failed(Throwable e, String at) { got.completeExceptionally(e); } });
        System.out.println(c.write(ByteBuffer.wrap("async".getBytes())).get()); System.out.println(got.get(10, TimeUnit.SECONDS));
        try { c.read(ByteBuffer.allocate(1), 100, TimeUnit.MILLISECONDS, null, null); } catch (NullPointerException e) { System.out.println("handler required"); }
        Future<Integer> pending = s.read(ByteBuffer.allocate(1)); System.out.println(pending.isDone()); s.close(); try { pending.get(10, TimeUnit.SECONDS); System.out.println("done"); } catch (ExecutionException e) { System.out.println(e.getCause().getClass().getSimpleName()); }
      }
    }
    Path f = Files.createTempFile("async", ".bin");
    try (AsynchronousFileChannel fc = AsynchronousFileChannel.open(f, StandardOpenOption.READ, StandardOpenOption.WRITE)) {
      System.out.println(fc.write(ByteBuffer.wrap("file".getBytes()), 10).get()); ByteBuffer r = ByteBuffer.allocate(20); System.out.println(fc.read(r, 0).get() + " " + fc.size());
    }
    Files.delete(f);
  }
}
