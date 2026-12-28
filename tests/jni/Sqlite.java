// jars: sqlite-jdbc-3.55.0.0.jar slf4j-api-2.0.20.jar
// native: libsqlitejdbc.so
// timeout: 180
import java.sql.*;

/** sqlite-jdbc with its own library: a database in a file, a transaction, a function written in Java, full text search. */
public class Sqlite {
    public static void main(String[] args) throws Exception {
        for (int open = 0; open < 2; open++) try (Connection c = DriverManager.getConnection("jdbc:sqlite:base.db"); Statement s = c.createStatement()) {
            if (open == 0) {
                try (ResultSet r = s.executeQuery("select sqlite_version()")) { r.next(); System.out.println("sqlite " + r.getString(1)); }
                s.execute("pragma journal_mode=wal");
                s.execute("create table t(id integer primary key, name text, v real)");
                c.setAutoCommit(false);
                try (PreparedStatement p = c.prepareStatement("insert into t values(?,?,?)")) {
                    for (int i = 0; i < 20000; i++) { p.setInt(1, i); p.setString(2, "g" + i % 10); p.setDouble(3, i * 0.5); p.addBatch(); }
                    p.executeBatch();
                }
                c.commit();
                c.setAutoCommit(true);
                s.execute("create virtual table f using fts5(body)");
                s.execute("insert into f values ('the quick brown fox'), ('a lazy dog')");
            }
            org.sqlite.Function.create(c, "twice", new org.sqlite.Function() {
                protected void xFunc() throws SQLException { result(value_double(0) * 2); }
            });
            try (ResultSet r = s.executeQuery("select name, count(*), sum(twice(v)) from t group by name order by 3 desc limit 3")) {
                while (r.next()) System.out.println(r.getString(1) + " " + r.getInt(2) + " " + r.getDouble(3));
            }
            try (ResultSet r = s.executeQuery("select body from f where f match 'quick'")) { while (r.next()) System.out.println(r.getString(1)); }
            System.out.println("deleted " + s.executeUpdate("delete from t where id < " + (open + 1) * 100));
            try { s.execute("select nothing from nowhere"); } catch (SQLException e) { System.out.println(e.getMessage().contains("no such table")); }
        }
    }
}
