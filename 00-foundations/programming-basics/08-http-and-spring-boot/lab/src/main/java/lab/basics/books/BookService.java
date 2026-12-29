package lab.basics.books;

import java.util.List;
import org.springframework.stereotype.Service;

/** Quy tắc nghiệp vụ. Không biết gì về HTTP. */
@Service
public class BookService {
    private final BookRepository books;

    public BookService(BookRepository books) {
        this.books = books;
    }

    public List<Book> all() {
        return books.findAll();
    }

    public Book get(long id) {
        return books.findById(id).orElseThrow(() -> new BookNotFoundException(id));
    }

    public Book add(NewBook book) {
        return books.insert(book);
    }

    public void remove(long id) {
        if (!books.delete(id)) {
            throw new BookNotFoundException(id);
        }
    }
}
