import jakarta.persistence.*;
import org.hibernate.cfg.Configuration;
import java.util.*;
public class Main {
    @Entity(name = "Author") public static class Author { @Id @GeneratedValue Long id; String name; @OneToMany(mappedBy = "author", cascade = CascadeType.ALL) List<Book> books = new ArrayList<>(); }
    @Entity(name = "Book") public static class Book { @Id @GeneratedValue Long id; String title; int yr; @ManyToOne(fetch = FetchType.LAZY) Author author; }
    public static void main(String[] args) {
        var cfg = new Configuration().addAnnotatedClass(Author.class).addAnnotatedClass(Book.class)
            .setProperty("hibernate.connection.url", "jdbc:h2:mem:t").setProperty("hibernate.hbm2ddl.auto", "create");
        try (var f = cfg.buildSessionFactory()) {
            f.inTransaction(s -> { for (int i = 0; i < 100; i++) { var a = new Author(); a.name = "a" + i; for (int k = 0; k < 5; k++) { var b = new Book(); b.title = "t" + i + "." + k; b.yr = 1900 + (i * 7 + k) % 120; b.author = a; a.books.add(b); } s.persist(a); } });
            f.inSession(s -> {
                System.out.println(s.createQuery("select count(*) from Book where yr > 1950", Long.class).getSingleResult());
                var l = s.createQuery("from Book b join fetch b.author where b.yr = 1950 order by b.title", Book.class).getResultList();
                System.out.println(l.size() + " " + (l.isEmpty() ? "" : l.get(0).title + " " + l.get(0).author.name));
                var b = s.createQuery("from Book where title = 't5.1'", Book.class).getSingleResult();
                System.out.println((b.author.getClass() != Author.class) + " " + b.author.name);
            });
        }
    }
}
