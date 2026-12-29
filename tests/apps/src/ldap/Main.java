import com.unboundid.ldap.listener.*;
import com.unboundid.ldap.sdk.*;
public class Main {
    public static void main(String[] args) throws Exception {
        var cfg = new InMemoryDirectoryServerConfig("dc=x,dc=y");
        cfg.setListenerConfigs(InMemoryListenerConfig.createLDAPConfig("l", java.net.InetAddress.getByName("127.0.0.1"), 0, null));
        cfg.addAdditionalBindCredentials("cn=admin", "pw");
        var s = new InMemoryDirectoryServer(cfg); s.startListening();
        try (var c = new LDAPConnection("127.0.0.1", s.getListenPort(), "cn=admin", "pw")) {
            c.add("dn: dc=x,dc=y", "objectClass: domain", "dc: x");
            c.add("dn: ou=p,dc=x,dc=y", "objectClass: organizationalUnit", "ou: p");
            for (int i = 0; i < 300; i++) c.add("dn: uid=u" + i + ",ou=p,dc=x,dc=y", "objectClass: inetOrgPerson", "uid: u" + i, "cn: User " + i, "sn: S" + i % 7);
            var r = c.search("dc=x,dc=y", SearchScope.SUB, "(&(sn=S3)(uid=u1*))");
            System.out.println(r.getEntryCount());
        }
        s.shutDown(true);
    }
}
