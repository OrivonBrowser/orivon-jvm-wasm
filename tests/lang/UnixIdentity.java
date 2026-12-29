// Who runs the program, as JAAS and the libraries built on it (Hadoop, Kafka) ask it.
public class UnixIdentity {
    public static void main(String[] args) {
        var user = new com.sun.security.auth.module.UnixSystem();
        System.out.println("name " + (user.getUsername() != null && !user.getUsername().isEmpty()));
        System.out.println("uid " + (user.getUid() >= 0));
        System.out.println("gid " + (user.getGid() >= 0));
        System.out.println("groups " + (user.getGroups() != null));
    }
}
