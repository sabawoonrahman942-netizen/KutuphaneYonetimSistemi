package com.kutuphane.repository;

import com.kutuphane.db.DatabaseManager;
import com.kutuphane.model.BookCopy;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class BookCopyRepository {

    // Kitabın fiziksel kopyalarını listele
    public List<BookCopy> findByBookId(int bookId) {

        List<BookCopy> copies = new ArrayList<>();

        String sql = "SELECT * FROM BookCopies WHERE book_id=?";

        try (Connection conn = DatabaseManager.getInstance().getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, bookId);

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    copies.add(new BookCopy(
                            rs.getInt("id"),
                            rs.getInt("book_id"),
                            rs.getString("status")
                    ));
                }
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return copies;
    }

    // Yeni fiziksel kopya oluştur
    public void addCopy(int bookId, Connection conn)
            throws SQLException {

        String sql = """
                INSERT INTO BookCopies (book_id, status)
                VALUES (?, 'AVAILABLE')
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, bookId);
            ps.executeUpdate();
        }
    }

    // Rafta bulunan bir kopyayı getir
    public BookCopy findAvailableCopy(int bookId, Connection conn)
            throws SQLException {

        String sql = """
                SELECT * FROM BookCopies
                WHERE book_id=? AND status='AVAILABLE'
                ORDER BY id LIMIT 1
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, bookId);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    return new BookCopy(
                            rs.getInt("id"),
                            rs.getInt("book_id"),
                            rs.getString("status")
                    );
                }
            }
        }

        return null;
    }

    // Kopya numarasından fiziksel kitabı bul
    public BookCopy findById(int id, Connection conn)
            throws SQLException {

        String sql = "SELECT * FROM BookCopies WHERE id=?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);

            try (ResultSet rs = ps.executeQuery()) {

                if (rs.next()) {
                    return new BookCopy(
                            rs.getInt("id"),
                            rs.getInt("book_id"),
                            rs.getString("status")
                    );
                }
            }
        }

        return null;
    }

    // Fiziksel kopyanın durumunu güncelle
    public boolean updateStatus(BookCopy copy, String oldStatus,
                                Connection conn) throws SQLException {

        String sql = """
                UPDATE BookCopies SET status=?
                WHERE id=? AND status=?
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, copy.getStatus());
            ps.setInt(2, copy.getId());
            ps.setString(3, oldStatus);

            return ps.executeUpdate() == 1;
        }
    }
}