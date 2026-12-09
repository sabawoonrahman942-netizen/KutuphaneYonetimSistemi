package com.kutuphane.repository;

import com.kutuphane.db.DatabaseManager;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

public class MemberRepository {
    public record CatalogEntry(int id, String title, String author, String isbn, String category,
                               String location, int total, int loaned, int available) {}

    public record LoanEntry(String title, String borrowed, String due, String returned,
                            int lateDays, double fine) {}

    public List<CatalogEntry> findCatalog() throws SQLException {
        String sql = """
                SELECT b.id, b.title, b.author, b.isbn, b.category, b.location,
                       COUNT(c.id) AS total,
                       COUNT(CASE WHEN c.status = 'LOANED' THEN 1 END) AS loaned,
                       COUNT(CASE WHEN c.status = 'AVAILABLE' THEN 1 END) AS available
                FROM Books b LEFT JOIN BookCopies c ON c.book_id = b.id
                GROUP BY b.id ORDER BY b.title, b.id
                """;
        List<CatalogEntry> books = new ArrayList<>();
        try (var connection = DatabaseManager.getInstance().getConnection();
             var statement = connection.prepareStatement(sql);
             var rows = statement.executeQuery()) {
            while (rows.next()) {
                books.add(new CatalogEntry(rows.getInt("id"), rows.getString("title"), rows.getString("author"),
                        rows.getString("isbn"), rows.getString("category"), rows.getString("location"),
                        rows.getInt("total"), rows.getInt("loaned"), rows.getInt("available")));
            }
        }
        return books;
    }

    public List<LoanEntry> findLoans(int memberId) throws SQLException {
        String sql = """
                SELECT COALESCE(b.title, 'Kitap #' || l.book_id) AS title,
                       l.loan_date, l.due_date, l.return_date, l.fine_amount,
                       MAX(0, CAST(julianday(COALESCE(l.return_date, date('now', 'localtime')))
                                   - julianday(l.due_date) AS INTEGER)) AS late_days,
                       COALESCE(s.daily_fine, 0) AS daily_fine
                FROM Loans l LEFT JOIN Books b ON b.id = l.book_id
                LEFT JOIN Settings s ON s.id = 1
                WHERE l.user_id = ?
                ORDER BY l.loan_date DESC, l.id DESC
                """;
        List<LoanEntry> loans = new ArrayList<>();
        try (var connection = DatabaseManager.getInstance().getConnection();
             var statement = connection.prepareStatement(sql)) {
            statement.setInt(1, memberId);
            try (var rows = statement.executeQuery()) {
                while (rows.next()) {
                    String returned = rows.getString("return_date");
                    int lateDays = rows.getInt("late_days");
                    double fine = returned == null
                            ? LateFeePolicy.daily().calculate(lateDays, rows.getDouble("daily_fine"))
                            : rows.getDouble("fine_amount");
                    loans.add(new LoanEntry(rows.getString("title"), rows.getString("loan_date"),
                            rows.getString("due_date"), returned, lateDays, fine));
                }
            }
        }
        return loans;
    }
}
