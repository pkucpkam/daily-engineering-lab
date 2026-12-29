package lab.basics.books;

import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.stereotype.Repository;

@Repository
public class BookRepository {
    private final JdbcClient jdbc;

    public BookRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<Book> findAll() {
        return jdbc.sql("SELECT id, title, price FROM book ORDER BY id LIMIT 100").query(Book.class).list();
    }

    public Optional<Book> findById(long id) {
        return jdbc.sql("SELECT id, title, price FROM book WHERE id = ?").param(id).query(Book.class).optional();
    }

    public Book insert(NewBook book) {
        var key = new GeneratedKeyHolder();
        jdbc.sql("INSERT INTO book (title, price) VALUES (?, ?)").params(book.title(), book.price()).update(key, "id");
        return new Book(key.getKeyAs(Long.class), book.title(), book.price());
    }

    public boolean delete(long id) {
        return jdbc.sql("DELETE FROM book WHERE id = ?").param(id).update() == 1;
    }
}
