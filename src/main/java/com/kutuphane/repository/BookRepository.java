package com.kutuphane.repository;

import com.kutuphane.model.Book;
import com.kutuphane.db.DatabaseManager;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class BookRepository implements IBaseRepository<Book> {

    private final BookCopyRepository copyRepository =
            new BookCopyRepository();

    private Connection getConnection() throws SQLException {
        return DatabaseManager.getInstance().getConnection();
    }

    // Kitap nesnesi oluştur
    private Book createBook(ResultSet rs) throws SQLException {
        Book book = new Book(
                rs.getInt("id"),
                rs.getString("title"),
                rs.getString("author"),
                rs.getString("isbn"),
                rs.getString("publisher"),
                rs.getInt("publication_year"),
                rs.getInt("total_quantity"),
                rs.getString("location")
        );
        book.setCategory(rs.getString("category"));
        return book;
    }

    // Kitapları listele
    @Override
    public List<Book> findAll() {

        List<Book> books = new ArrayList<>();

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(
                     "SELECT * FROM Books ORDER BY title")) {

            while (rs.next()) {
                books.add(createBook(rs));
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return books;
    }

    // Yeni kitap ve fiziksel kopyalarını oluştur
    @Override
    public Book save(Book book) {

        String sql = """
                INSERT INTO Books
                (title, author, isbn, publisher,
                 publication_year, total_quantity,
                 available_quantity, location, category)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = getConnection()) {

            conn.setAutoCommit(false);

            try (PreparedStatement ps = conn.prepareStatement(
                    sql, Statement.RETURN_GENERATED_KEYS)) {

                ps.setString(1, book.getTitle());
                ps.setString(2, book.getAuthor());
                ps.setString(3, book.getIsbn());
                ps.setString(4, book.getPublisher());
                ps.setInt(5, book.getYear());
                ps.setInt(6, book.getQuantity());
                ps.setInt(7, book.getQuantity());
                ps.setString(8, book.getLocation());
                ps.setString(9, book.getCategory());

                ps.executeUpdate();

                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (!keys.next()) {
                        throw new SQLException("Kitap ID alınamadı.");
                    }

                    book.setId(keys.getInt(1));
                }

                for (int i = 0; i < book.getQuantity(); i++) {
                    copyRepository.addCopy(book.getId(), conn);
                }

                conn.commit();
                return book;

            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }

        } catch (SQLException e) {
            e.printStackTrace();
            return null;
        }
    }

    // Kitap bilgilerini ve kopya sayısını güncelle
    @Override
    public Book update(Book book) {

        String sql = """
                UPDATE Books SET title=?, author=?, isbn=?,
                publisher=?, publication_year=?, total_quantity=?,
                location=?, category=? WHERE id=?
                """;

        try (Connection conn = getConnection()) {

            conn.setAutoCommit(false);

            try (PreparedStatement ps = conn.prepareStatement(sql)) {

                int current = countCopies(
                        book.getId(), null, conn);

                int difference = book.getQuantity() - current;

                if (difference > 0) {

                    for (int i = 0; i < difference; i++) {
                        copyRepository.addCopy(book.getId(), conn);
                    }

                } else if (difference < 0) {

                    removeAvailableCopies(
                            book.getId(), -difference, conn);
                }

                ps.setString(1, book.getTitle());
                ps.setString(2, book.getAuthor());
                ps.setString(3, book.getIsbn());
                ps.setString(4, book.getPublisher());
                ps.setInt(5, book.getYear());
                ps.setInt(6, book.getQuantity());
                ps.setString(7, book.getLocation());
                ps.setString(8, book.getCategory());
                ps.setInt(9, book.getId());

                if (ps.executeUpdate() != 1) {
                    throw new SQLException("Kitap bulunamadı.");
                }

                updateStock(book.getId(), conn);

                conn.commit();
                return book;

            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }

        } catch (SQLException e) {
            e.printStackTrace();
            return null;
        }
    }

    // Fiziksel kopya sayısını getir
    private int countCopies(int bookId, String status,
                            Connection conn) throws SQLException {

        String sql = "SELECT COUNT(*) FROM BookCopies WHERE book_id=?";

        if (status != null) {
            sql += " AND status=?";
        }

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, bookId);

            if (status != null) {
                ps.setString(2, status);
            }

            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    // Sadece raftaki ve geçmiş kaydı olmayan kopyaları azalt
    private void removeAvailableCopies(int bookId, int amount,
                                       Connection conn)
            throws SQLException {

        String sql = """
                DELETE FROM BookCopies WHERE id IN (
                    SELECT id FROM BookCopies
                    WHERE book_id=? AND status='AVAILABLE'
                    AND NOT EXISTS (
                        SELECT 1 FROM Loans
                        WHERE Loans.copy_id=BookCopies.id
                    )
                    AND NOT EXISTS (
                        SELECT 1 FROM Reservations
                        WHERE Reservations.copy_id=BookCopies.id
                    )
                    ORDER BY id DESC LIMIT ?
                )
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, bookId);
            ps.setInt(2, amount);

            if (ps.executeUpdate() != amount) {
                throw new SQLException("Yeterli silinebilir kopya yok.");
            }
        }
    }

    // Stok bilgisini güncelle
    public void updateStock(int bookId, Connection conn)
            throws SQLException {

        String sql = """
                UPDATE Books SET available_quantity=?
                WHERE id=?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, countCopies(bookId, "AVAILABLE", conn));
            ps.setInt(2, bookId);
            ps.executeUpdate();
        }
    }

    // Kitap sil
    @Override
    public void delete(int id) {

        try (Connection conn = getConnection()) {

            conn.setAutoCommit(false);

            try (PreparedStatement check = conn.prepareStatement("""
                    SELECT
                    (SELECT COUNT(*) FROM Loans WHERE book_id=?)
                    +
                    (SELECT COUNT(*) FROM Reservations WHERE book_id=?)
                    """);
                 PreparedStatement copies = conn.prepareStatement(
                         "DELETE FROM BookCopies WHERE book_id=?");
                 PreparedStatement book = conn.prepareStatement(
                         "DELETE FROM Books WHERE id=?")) {

                check.setInt(1, id);
                check.setInt(2, id);

                try (ResultSet rs = check.executeQuery()) {
                    if (rs.next() && rs.getInt(1) > 0) {
                        throw new SQLException(
                                "İşlem geçmişi bulunan kitap silinemez.");
                    }
                }

                copies.setInt(1, id);
                copies.executeUpdate();

                book.setInt(1, id);
                book.executeUpdate();

                conn.commit();

            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }

        } catch (SQLException e) {
            throw new IllegalStateException(e.getMessage(), e);
        }
    }

    // ID ile kitap bul
    @Override
    public Book findById(int id) {

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM Books WHERE id=?")) {

            ps.setInt(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return createBook(rs);
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    // Ödünçteki kitap sayısı
    public int getLoanCount(int bookId) {

        try (Connection conn = getConnection()) {

            return countCopies(bookId, "LOANED", conn);

        } catch (SQLException e) {
            throw new IllegalStateException(e);
        }
    }
}