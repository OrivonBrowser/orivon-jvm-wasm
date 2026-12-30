import java.io.*; import java.nio.*; import java.nio.channels.*; import java.nio.file.*; import java.util.*;
// What each call on a file takes: tests/launch.sh <root> 240 -cp @APP@ FileCalls, in Node and with LAUNCH_TAB=1.
public class FileCalls { interface W { void run() throws Exception; }
 static void t(String n, int k, W w) throws Exception { for (int r=0;r<2;r++) { long b=System.nanoTime(); w.run(); double us=(System.nanoTime()-b)/1000.0/k; if (r==1) System.out.printf("%-34s %9.1f us each%n", n, us);} }
 public static void main(String[] a) throws Exception {
  Path d=Files.createTempDirectory("fc"), f=d.resolve("f"); byte[] kb=new byte[1024]; int N=1000;
  t("append 1 byte, stream",N,()->{ try(OutputStream o=new FileOutputStream(f.toFile(),true)){ for(int i=0;i<N;i++) o.write('x'); }});
  t("append 1 byte, channel",N,()->{ try(FileChannel o=FileChannel.open(f,StandardOpenOption.APPEND)){ for(int i=0;i<N;i++) o.write(ByteBuffer.wrap(new byte[1])); }});
  t("write 1 byte in place",N,()->{ try(RandomAccessFile o=new RandomAccessFile(f.toFile(),"rw")){ for(int i=0;i<N;i++) o.write('x'); }});
  t("read 1 byte",N,()->{ try(FileInputStream o=new FileInputStream(f.toFile())){ for(int i=0;i<N;i++) o.read(); }});
  t("write 1 KB",N,()->{ try(OutputStream o=new FileOutputStream(f.toFile())){ for(int i=0;i<N;i++) o.write(kb); }});
  t("write 1 MB",20,()->{ try(OutputStream o=new FileOutputStream(f.toFile())){ for(int i=0;i<20;i++) o.write(new byte[1<<20]); }});
  t("read 1 MB",20,()->{ try(InputStream o=new FileInputStream(f.toFile())){ byte[] m=new byte[1<<20]; while(o.read(m)>0); }});
  t("force",50,()->{ try(FileChannel o=FileChannel.open(f,StandardOpenOption.WRITE)){ for(int i=0;i<50;i++){ o.write(ByteBuffer.wrap(new byte[1])); o.force(true);} }});
  t("exists",N,()->{ for(int i=0;i<N;i++) Files.exists(f); });
  t("exists, not there",N,()->{ for(int i=0;i<N;i++) Files.exists(d.resolve("n"+i)); });
  t("create, write 1 KB, delete",300,()->{ for(int i=0;i<300;i++){ Path p=d.resolve("c"+i); Files.write(p,kb); Files.delete(p);} });
  t("open and close",300,()->{ for(int i=0;i<300;i++) new FileInputStream(f.toFile()).close(); });
 } }
