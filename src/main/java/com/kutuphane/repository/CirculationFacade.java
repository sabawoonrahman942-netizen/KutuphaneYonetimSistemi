package com.kutuphane.repository;

import com.kutuphane.db.DatabaseManager;
import com.kutuphane.model.BookCopy;
import com.kutuphane.model.User;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class CirculationFacade {
    public record Reservation(int id, String member, String book, String date, String status, Integer copyId) {
        @Override public String toString() {
            String label = switch (status) {
                case "WAITING" -> "Bekliyor";
                case "ASSIGNED" -> "Ayrıldı, kopya #" + copyId;
                case "FULFILLED" -> "Ödünç verildi";
                case "CANCELLED" -> "İptal";
                default -> status;
            };
            return "#" + id + " · " + member + " · " + book + " · " + date + " · " + label;
        }
    }

    private final BookCopyRepository copies = new BookCopyRepository();
    private final BookRepository books = new BookRepository();
    private final List<Runnable> observers = new ArrayList<>();

    public void addObserver(Runnable observer) {
        observers.add(observer);
    }

    public List<Reservation> reservations(User actor) throws SQLException {
        boolean staff = isStaff(actor);
        if (!staff) requireMember(actor);
        String sql = """
                SELECT r.*,u.full_name,b.title FROM Reservations r
                JOIN Users u ON u.id=r.user_id JOIN Books b ON b.id=r.book_id
                """ + (staff ? "" : " WHERE r.user_id=?") + " ORDER BY r.id";
        try (var c = DatabaseManager.getInstance().getConnection();
             var ps = c.prepareStatement(sql)) {
            if (!staff) ps.setInt(1, actor.getId());
            try (var rows = ps.executeQuery()) {
                List<Reservation> result = new ArrayList<>();
                while (rows.next()) {
                    int copy = rows.getInt("copy_id");
                    Integer copyId = rows.wasNull() ? null : copy;
                    result.add(new Reservation(rows.getInt("id"), rows.getString("full_name"),
                            rows.getString("title"), rows.getString("reservation_date"),
                            rows.getString("status"), copyId));
                }
                return result;
            }
        }
    }

    public void request(User actor, int bookId) throws SQLException {
        requireMember(actor);
        change(c -> {
            int updated = write(c, """
                    INSERT INTO Reservations(user_id,book_id)
                    SELECT ?,b.id FROM Books b WHERE b.id=?
                    AND EXISTS (SELECT 1 FROM Users WHERE id=? AND role='UYE')
                    AND EXISTS (SELECT 1 FROM BookCopies WHERE book_id=b.id AND status IN ('AVAILABLE','LOANED','RESERVED'))
                    AND NOT EXISTS (SELECT 1 FROM Reservations WHERE book_id=b.id AND user_id=?
                                    AND status IN ('WAITING','ASSIGNED'))
                    """, actor.getId(), bookId, actor.getId(), actor.getId());
            if (updated != 1) throw new IllegalArgumentException("Bu kitap için yeni rezervasyon oluşturulamadı.");
        });
    }

    public void assign(User actor, int id) throws SQLException {
        requireStaff(actor);
        change(c -> {
            int bookId;
            try (var ps = c.prepareStatement("""
                    SELECT book_id FROM Reservations r WHERE id=? AND status='WAITING'
                    AND NOT EXISTS (SELECT 1 FROM Reservations q
                                    WHERE q.book_id=r.book_id AND q.status='WAITING' AND q.id<r.id)
                    """)) {
                ps.setInt(1, id);
                try (var row = ps.executeQuery()) {
                    if (!row.next()) throw new IllegalArgumentException("Sıradaki bekleyen talebi seçin.");
                    bookId = row.getInt(1);
                }
            }
            BookCopy copy = copies.findAvailableCopy(bookId, c);
            if (copy == null || !copy.reserve() || !copies.updateStatus(copy, "AVAILABLE", c))
                throw new IllegalArgumentException("Ayrılabilecek uygun kopya yok.");
            write(c, "UPDATE Reservations SET status='ASSIGNED',copy_id=? WHERE id=?", copy.getId(), id);
            books.updateStock(bookId, c);
        });
    }

    public void cancel(User actor, int id) throws SQLException {
        boolean staff = isStaff(actor);
        if (!staff) requireMember(actor);
        change(c -> {
            try (var ps = c.prepareStatement("""
                    SELECT book_id,copy_id FROM Reservations WHERE id=?
                    AND status IN ('WAITING','ASSIGNED') AND (?=1 OR user_id=?)
                    """)) {
                ps.setInt(1, id);
                ps.setInt(2, staff ? 1 : 0);
                ps.setInt(3, actor.getId());
                try (var row = ps.executeQuery()) {
                    if (!row.next()) throw new IllegalArgumentException("İptal edilebilecek bir rezervasyon seçin.");
                    int bookId = row.getInt("book_id");
                    int copyId = row.getInt("copy_id");
                    if (!row.wasNull()) {
                        BookCopy copy = copies.findById(copyId, c);
                        if (copy == null || !copy.releaseReservation() || !copies.updateStatus(copy, "RESERVED", c))
                            throw new SQLException("Ayrılan kopya rafa alınamadı.");
                    }
                    write(c, "UPDATE Reservations SET status='CANCELLED',copy_id=NULL WHERE id=?", id);
                    books.updateStock(bookId, c);
                }
            }
        });
    }

    public void addCopy(User actor, int bookId) throws SQLException {
        requireStaff(actor);
        change(c -> {
            copies.addCopy(bookId, c);
            write(c, "UPDATE Books SET total_quantity=(SELECT COUNT(*) FROM BookCopies WHERE book_id=?) WHERE id=?",
                    bookId, bookId);
            books.updateStock(bookId, c);
        });
    }

    public void updateCopy(User actor, int copyId, String target) throws SQLException {
        requireStaff(actor);
        change(c -> {
            BookCopy copy = copies.findById(copyId, c);
            if (copy == null) throw new IllegalArgumentException("Kopya bulunamadı.");
            String previous = copy.getStatus();
            boolean allowed = switch (target) {
                case "LOST" -> copy.markLost();
                case "DAMAGED" -> copy.markDamaged();
                case "AVAILABLE" -> copy.restore();
                default -> false;
            };
            if (!allowed || !copies.updateStatus(copy, previous, c))
                throw new IllegalArgumentException("Bu kopya seçilen duruma geçirilemez.");
            books.updateStock(copy.getBookId(), c);
        });
    }

    private void change(DatabaseChange action) throws SQLException {
        try (var c = DatabaseManager.getInstance().getConnection()) {
            c.setAutoCommit(false);
            try {
                action.run(c);
                c.commit();
            } catch (SQLException | RuntimeException e) {
                c.rollback();
                throw e;
            }
        }
        observers.forEach(Runnable::run);
    }

    private static int write(Connection c, String sql, int... values) throws SQLException {
        try (var ps = c.prepareStatement(sql)) {
            for (int i = 0; i < values.length; i++) ps.setInt(i + 1, values[i]);
            return ps.executeUpdate();
        }
    }

    private static boolean isStaff(User user) {
        return user != null && ("ADMIN".equals(user.getRole()) || "PERSONEL".equals(user.getRole()));
    }

    private static void requireStaff(User user) {
        if (!isStaff(user)) throw new IllegalArgumentException("İşlem personel yetkisi gerektirir.");
    }

    private static void requireMember(User user) {
        if (user == null || !"UYE".equals(user.getRole())) throw new IllegalArgumentException("İşlem üye yetkisi gerektirir.");
    }

    @FunctionalInterface
    private interface DatabaseChange {
        void run(Connection connection) throws SQLException;
    }
}