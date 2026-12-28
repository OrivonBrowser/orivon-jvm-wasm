// jars: h2-2.6.260.jar
// timeout: 180
import java.sql.*;

public class H2 {
  public static void main(String[] args) throws Exception {
    for (int open = 0; open < 2; open++) try (Connection c = DriverManager.getConnection("jdbc:h2:./base", "sa", ""); Statement s = c.createStatement()) {
      if (open == 0) {
        s.execute("create table t(id int primary key, name varchar, v double)"); c.setAutoCommit(false);
        try (PreparedStatement p = c.prepareStatement("insert into t values(?,?,?)")) { for (int i = 0; i < 5000; i++) { p.setInt(1, i); p.setString(2, "g" + i % 10); p.setDouble(3, i * 0.5); p.addBatch(); } p.executeBatch(); }
        c.commit(); c.setAutoCommit(true); s.execute("create index ix on t(name)");
      }
      try (ResultSet r = s.executeQuery("select name, count(*), sum(v) from t group by name order by sum(v) desc limit 3")) { while (r.next()) System.out.println(r.getString(1) + " " + r.getInt(2) + " " + r.getDouble(3)); }
      System.out.println(s.executeUpdate("delete from t where id < " + (open + 1) * 100));
    }
  }
}
