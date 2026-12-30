public class Main {
    static void sql(java.sql.Connection c) throws Exception {
        try (var s = c.createStatement()) {
            s.execute("create table p(id int primary key, name varchar(40), grp int, amount decimal(10,2))");
            s.execute("create index ig on p(grp)");
            c.setAutoCommit(false);
            try (var i = c.prepareStatement("insert into p values(?,?,?,?)")) {
                for (int k = 0; k < 20000; k++) { i.setInt(1, k); i.setString(2, "n" + (k * 7919 % 20011)); i.setInt(3, k % 17); i.setBigDecimal(4, java.math.BigDecimal.valueOf(k * 13L % 100000, 2)); i.addBatch(); }
                i.executeBatch();
            }
            c.commit();
            show(s, "select count(*), sum(amount), min(name), max(name) from p");
            show(s, "select grp, count(*), sum(amount) from p group by grp order by 3 desc, 1 fetch first 3 rows only");
            show(s, "select a.id, b.id from p a join p b on b.id = a.id + 1 where a.grp = 3 and a.amount > 900 order by a.id fetch first 3 rows only");
            s.executeUpdate("update p set grp = grp + 100 where id < 500"); c.rollback();
            s.executeUpdate("delete from p where grp = 5"); c.commit();
            show(s, "select count(*), count(distinct grp) from p where grp < 100");
            c.commit();
        }
    }
    static void show(java.sql.Statement s, String q) throws Exception {
        try (var r = s.executeQuery(q)) {
            while (r.next()) { var b = new StringBuilder(); for (int i = 1; i <= r.getMetaData().getColumnCount(); i++) b.append(r.getString(i)).append('|'); System.out.println(b); }
        }
    }

    public static void main(String[] a) throws Exception {
        try (var c = java.sql.DriverManager.getConnection("jdbc:derby:db;create=true")) { sql(c); }
        try (var c = java.sql.DriverManager.getConnection("jdbc:derby:db"); var s = c.createStatement()) { show(s, "select count(*) from p"); }
        try { java.sql.DriverManager.getConnection("jdbc:derby:;shutdown=true"); } catch (java.sql.SQLException e) { System.out.println("down " + e.getSQLState()); }
    }
}
