import com.google.crypto.tink.*;
import com.google.crypto.tink.aead.*;
import com.google.crypto.tink.signature.*;
import com.google.crypto.tink.mac.*;
public class Main {
    public static void main(String[] a) throws Exception {
        AeadConfig.register(); SignatureConfig.register(); MacConfig.register();
        for (String t : new String[] {"AES256_GCM", "AES128_CTR_HMAC_SHA256", "XCHACHA20_POLY1305", "CHACHA20_POLY1305"}) {
            var h = KeysetHandle.generateNew(KeyTemplates.get(t));
            var aead = h.getPrimitive(RegistryConfiguration.get(), Aead.class);
            byte[] pt = new byte[500000];
            var ct = aead.encrypt(pt, "ad".getBytes());
            System.out.println(t + " " + java.util.Arrays.equals(aead.decrypt(ct, "ad".getBytes()), pt));
        }
        var s = KeysetHandle.generateNew(KeyTemplates.get("ECDSA_P256"));
        var sig = s.getPrimitive(RegistryConfiguration.get(), PublicKeySign.class).sign("x".getBytes());
        s.getPublicKeysetHandle().getPrimitive(RegistryConfiguration.get(), PublicKeyVerify.class).verify(sig, "x".getBytes());
        System.out.println("verified");
    }
}
