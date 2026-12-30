import org.apache.ftpserver.*;
import org.apache.ftpserver.listener.ListenerFactory;
import org.apache.ftpserver.usermanager.impl.*;
import org.apache.commons.net.ftp.FTPClient;
import java.io.*;
public class Main {
    public static void main(String[] args) throws Exception {
        new File("root").mkdir();
        var sf = new FtpServerFactory(); var l = new ListenerFactory(); l.setServerAddress("127.0.0.1"); l.setPort(12121); sf.addListener("default", l.createListener());
        var um = new org.apache.ftpserver.usermanager.PropertiesUserManagerFactory().createUserManager();
        var u = new BaseUser(); u.setName("u"); u.setPassword("p"); u.setHomeDirectory(new File("root").getAbsolutePath()); u.setAuthorities(java.util.List.of(new WritePermission())); um.save(u); sf.setUserManager(um);
        var s = sf.createServer(); s.start();
        var c = new FTPClient(); c.connect("127.0.0.1", 12121); System.out.println(c.login("u", "p")); c.enterLocalPassiveMode(); c.setFileType(FTPClient.BINARY_FILE_TYPE);
        byte[] data = new byte[1 << 20]; new java.util.Random(2).nextBytes(data);
        System.out.println(c.storeFile("a.bin", new ByteArrayInputStream(data)));
        var out = new ByteArrayOutputStream(); c.retrieveFile("a.bin", out); System.out.println(java.util.Arrays.equals(out.toByteArray(), data) + " " + c.listFiles().length);
        c.logout(); c.disconnect(); s.stop(); System.exit(0);
    }
}
