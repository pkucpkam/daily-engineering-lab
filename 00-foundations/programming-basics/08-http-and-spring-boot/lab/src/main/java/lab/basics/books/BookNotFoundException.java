package lab.basics.books;

public class BookNotFoundException extends RuntimeException {
    public BookNotFoundException(long id) {
        super("Không có sách " + id);
    }
}
