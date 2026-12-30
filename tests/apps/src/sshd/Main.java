import org.apache.sshd.server.SshServer;
import org.apache.sshd.server.keyprovider.SimpleGeneratorHostKeyProvider;
import org.apache.sshd.client.SshClient;
import org.apache.sshd.client.channel.ClientChannelEvent;
import org.apache.sshd.sftp.client.SftpClientFactory;
import org.apache.sshd.sftp.server.SftpSubsystemFactory;
import java.util.concurrent.TimeUnit;
import java.nio.file.*;
public class Main {
    public static void main(String[] args) throws Exception {
        var s = SshServer.setUpDefaultServer(); s.setHost("127.0.0.1"); s.setPort(0);
        s.setKeyPairProvider(new SimpleGeneratorHostKeyProvider(Path.of("hostkey.ser")));
        s.setPasswordAuthenticator((u, p, x) -> p.equals("pw"));
        s.setSubsystemFactories(java.util.List.of(new SftpSubsystemFactory()));
        s.setCommandFactory((ch, cmd) -> new org.apache.sshd.server.command.Command() {
            java.io.OutputStream out; org.apache.sshd.server.ExitCallback exit;
            public void setInputStream(java.io.InputStream i) {} public void setOutputStream(java.io.OutputStream o) { out = o; } public void setErrorStream(java.io.OutputStream e) {} public void setExitCallback(org.apache.sshd.server.ExitCallback c) { exit = c; }
            public void start(org.apache.sshd.server.channel.ChannelSession c, org.apache.sshd.server.Environment e) throws java.io.IOException { out.write(("ran " + cmd + "\n").getBytes()); out.flush(); exit.onExit(7); }
            public void destroy(org.apache.sshd.server.channel.ChannelSession c) {}
        });
        s.start();
        var c = SshClient.setUpDefaultClient(); c.start();
        try (var ses = c.connect("u", "127.0.0.1", s.getPort()).verify(30000).getSession()) {
            ses.addPasswordIdentity("pw"); ses.auth().verify(30000);
            var out = new java.io.ByteArrayOutputStream();
            try (var ch = ses.createExecChannel("date")) { ch.setOut(out); ch.open().verify(30000); ch.waitFor(java.util.EnumSet.of(ClientChannelEvent.CLOSED), 30000); System.out.print(out + "" + ch.getExitStatus() + "\n"); }
            try (var f = SftpClientFactory.instance().createSftpFileSystem(ses)) {
                byte[] data = new byte[1 << 20]; new java.util.Random(1).nextBytes(data);
                var p = f.getPath(Path.of("up.bin").toAbsolutePath().toString());
                Files.write(p, data); System.out.println(java.util.Arrays.equals(Files.readAllBytes(p), data) + " " + Files.size(Path.of("up.bin")));
            }
        }
        c.stop(); s.stop(true); System.exit(0);
    }
}
