import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;
import java.util.Random;
import net.i2p.I2PAppContext;
import net.i2p.crypto.EncType;
import net.i2p.crypto.KeyPair;
import net.i2p.crypto.SigType;
import net.i2p.data.Base64;
import net.i2p.data.KeyCertificate;
import net.i2p.data.SigningPrivateKey;
import net.i2p.data.SigningPublicKey;
import net.i2p.data.SimpleDataStructure;
import net.i2p.data.router.RouterAddress;
import net.i2p.data.router.RouterIdentity;
import net.i2p.data.router.RouterInfo;
import net.i2p.util.OrderedProperties;

/**
 * Routers that are known and do not answer, as most entries of a real router's database: `Peers <folder> <count>` writes
 * that many signed descriptions, `<n>.info`, of the network 99, at addresses of this computer where nothing listens.
 */
public class Peers {
    public static void main(String[] args) throws Exception {
        File folder = new File(args[0]);
        int count = Integer.parseInt(args[1]);
        Files.createDirectories(folder.toPath());
        I2PAppContext context = I2PAppContext.getGlobalContext();
        Random random = new Random();
        for (int n = 0; n < count; n++) {
            KeyPair keys = context.keyGenerator().generatePKIKeys(EncType.ECIES_X25519);
            SimpleDataStructure[] signing = context.keyGenerator().generateSigningKeys(SigType.EdDSA_SHA512_Ed25519);
            RouterIdentity identity = new RouterIdentity();
            identity.setCertificate(new KeyCertificate(SigType.EdDSA_SHA512_Ed25519, EncType.ECIES_X25519));
            identity.setPublicKey(keys.getPublic());
            identity.setSigningPublicKey((SigningPublicKey) signing[0]);
            byte[] padding = new byte[320];
            byte[] some = new byte[32];
            random.nextBytes(some);
            for (int i = 0; i < padding.length; i += some.length) System.arraycopy(some, 0, padding, i, some.length);
            identity.setPadding(padding);

            String host = "127." + (1 + random.nextInt(250)) + "." + random.nextInt(256) + "." + (1 + random.nextInt(250));
            String port = String.valueOf(2000 + random.nextInt(7000));
            OrderedProperties tcp = new OrderedProperties(), udp = new OrderedProperties();
            for (Properties one : List.of(tcp, udp)) {
                one.setProperty("host", host);
                one.setProperty("port", port);
                one.setProperty("v", "2");
                one.setProperty("s", Base64.encode(context.keyGenerator().generatePKIKeys(EncType.ECIES_X25519).getPublic().getData()));
            }
            tcp.setProperty("i", bytes(random, 16));
            udp.setProperty("i", bytes(random, 32));
            udp.setProperty("caps", "4");
            List<RouterAddress> addresses = new ArrayList<>(List.of(new RouterAddress("NTCP2", tcp, 14), new RouterAddress("SSU2", udp, 5)));

            RouterInfo info = new RouterInfo();
            info.setIdentity(identity);
            info.setAddresses(addresses);
            info.setPublished(System.currentTimeMillis() - random.nextInt(30 * 60_000));
            OrderedProperties options = new OrderedProperties();
            // G: takes part in no tunnel. A router tries the others for its tunnels, and one in six is about what it can stand.
            options.setProperty("caps", "LNOPX".charAt(n % 5) + "R" + (n % 6 == 0 ? "" : "G"));
            options.setProperty("netId", "99");
            options.setProperty("router.version", "0.9.71");
            info.setOptions(options);
            info.sign((SigningPrivateKey) signing[1]);
            if (!info.isValid()) throw new IllegalStateException("not a valid description");
            try (OutputStream out = new FileOutputStream(new File(folder, n + ".info"))) { info.writeBytes(out); }
        }
    }

    private static String bytes(Random random, int length) {
        byte[] some = new byte[length];
        random.nextBytes(some);
        return Base64.encode(some);
    }
}
