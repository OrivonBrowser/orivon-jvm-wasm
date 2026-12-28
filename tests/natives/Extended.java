// needs: network
import java.io.*;
import java.net.*;
import java.nio.*;
import java.nio.channels.*;
import java.nio.file.*;
import java.nio.file.attribute.*;
import java.util.*;
import jdk.net.ExtendedSocketOptions;

public class Extended {
  public static void main(String[] args) throws Exception {
    try (ServerSocketChannel ss = ServerSocketChannel.open().bind(new InetSocketAddress("127.0.0.1", 0)); SocketChannel c = SocketChannel.open(ss.getLocalAddress()); SocketChannel s = ss.accept()) {
      c.setOption(ExtendedSocketOptions.TCP_KEEPIDLE, 77); c.setOption(ExtendedSocketOptions.TCP_KEEPINTERVAL, 11); c.setOption(ExtendedSocketOptions.TCP_KEEPCOUNT, 4); c.setOption(ExtendedSocketOptions.TCP_QUICKACK, true);
      System.out.println(c.getOption(ExtendedSocketOptions.TCP_KEEPIDLE) + " " + c.getOption(ExtendedSocketOptions.TCP_KEEPINTERVAL) + " " + c.getOption(ExtendedSocketOptions.TCP_KEEPCOUNT));
      System.out.println(ss.supportedOptions().contains(StandardSocketOptions.SO_REUSEPORT));
      ByteBuffer[] many = new ByteBuffer[20]; for (int i = 0; i < 20; i++) many[i] = ByteBuffer.wrap(new byte[] {(byte) i, 1}); long n = 0; while (n < 40) n += c.write(many); ByteBuffer in = ByteBuffer.allocate(40); while (in.hasRemaining()) s.read(in); System.out.println(n + " " + in.get(38));
    }
    Path u = Path.of("sock"); try (ServerSocketChannel ss = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(u)); SocketChannel c = SocketChannel.open(UnixDomainSocketAddress.of(u)); SocketChannel s = ss.accept()) {
      var who = s.getOption(ExtendedSocketOptions.SO_PEERCRED); System.out.println(who.user().getName().equals(System.getProperty("user.name"))); c.write(ByteBuffer.wrap("unix".getBytes())); ByteBuffer b = ByteBuffer.allocate(4); s.read(b); System.out.println(new String(b.array()));
    }
    Path f = Files.writeString(Path.of("a"), "x"); var v = Files.getFileAttributeView(f, UserDefinedFileAttributeView.class); v.write("note", ByteBuffer.wrap("kept".getBytes())); ByteBuffer b = ByteBuffer.allocate(v.size("note")); v.read("note", b); System.out.println(new String(b.array()) + " " + v.list()); v.delete("note"); System.out.println(v.list());
    Files.setPosixFilePermissions(f, PosixFilePermissions.fromString("rwxr-x---")); System.out.println(PosixFilePermissions.toString(Files.getPosixFilePermissions(f)) + " " + Files.isExecutable(f) + " " + Files.getOwner(f).getName().equals(System.getProperty("user.name")));
    Files.setLastModifiedTime(f, FileTime.fromMillis(1234567890123L)); System.out.println(Files.getLastModifiedTime(f).toMillis() + " " + Files.readAttributes(f, "unix:nlink,mode"));
    FileStore st = Files.getFileStore(f); System.out.println((st.getTotalSpace() > 0) + " " + (st.getUsableSpace() > 0) + " " + st.supportsFileAttributeView("posix"));
    try (SecureDirectoryStream<Path> d = (SecureDirectoryStream<Path>) Files.newDirectoryStream(Path.of("."))) { d.move(Path.of("a"), d, Path.of("b")); System.out.println(Files.exists(Path.of("b"))); d.deleteFile(Path.of("b")); }
    try (Pipe.SourceChannel r = null) { Pipe p = Pipe.open(); p.sink().write(ByteBuffer.wrap(new byte[] {3})); ByteBuffer one = ByteBuffer.allocate(1); p.source().read(one); System.out.println(one.get(0)); }
    try { new ServerSocket().bind(new InetSocketAddress("8.8.8.8", 0)); } catch (BindException e) { System.out.println("not this computer's"); }
    System.out.println(InetAddress.getLoopbackAddress().isReachable(2000));
  }
}
