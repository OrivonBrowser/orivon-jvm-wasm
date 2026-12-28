// release: 25
import java.security.*;
import java.util.*;

public class Providers {
  public static void main(String[] args) throws Exception {
    List<String> names = Arrays.stream(Security.getProviders()).map(Provider::getName).toList();
    for (String n : new String[] {"SUN", "SunRsaSign", "SunEC", "SunJSSE", "SunJCE"}) System.out.println(n + " " + names.contains(n));
    for (String a : new String[] {"ML-KEM-768", "ML-DSA-65"}) System.out.println(a + " " + KeyPairGenerator.getInstance(a).generateKeyPair().getPublic().getEncoded().length);
  }
}
