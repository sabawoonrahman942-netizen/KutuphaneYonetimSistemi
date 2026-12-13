package com.kutuphane.repository;

import com.kutuphane.db.DatabaseManager;
import com.kutuphane.db.Passwords;
import com.kutuphane.model.User;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class UserRepository implements IBaseRepository<User> {

    private Connection getOpenConnection() throws SQLException {
        return DatabaseManager.getInstance().getConnection();
    }

    // Kullanıcı girişi
    public User authenticate(String username, String password) {

        String sql = """
                SELECT * FROM Users WHERE username=?
                    OR (email IS NOT NULL AND email<>'' AND lower(trim(email))=lower(?) AND 1=(SELECT COUNT(*) FROM Users u WHERE lower(trim(u.email))=lower(trim(Users.email))))
                    OR CAST(id AS TEXT)=?
                ORDER BY CASE WHEN username=? THEN 0 WHEN CAST(id AS TEXT)=? THEN 1 ELSE 2 END, id
                """;

        try (Connection conn = getOpenConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            for (int i = 1; i <= 5; i++) ps.setString(i, username.strip());

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (Passwords.matches(password, rs.getString("password_hash"))) {
                        return UserRepositoryFactory.createUserFromResultSet(rs);
                    }
                }
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    public List<User> findMembers() throws SQLException {
        List<User> members = new ArrayList<>();
        try (var conn = getOpenConnection();
             var stmt = conn.createStatement();
             var rows = stmt.executeQuery("SELECT * FROM Users WHERE role='UYE' ORDER BY full_name, username")) {
            while (rows.next()) members.add(UserRepositoryFactory.createUserFromResultSet(rows));
        }
        return members;
    }

    // Kullanıcıları listele
    @Override
    public List<User> findAll() {

        List<User> users = new ArrayList<>();

        try (Connection conn = getOpenConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery("SELECT * FROM Users")) {

            while (rs.next()) {
                users.add(UserRepositoryFactory.createUserFromResultSet(rs));
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return users;
    }

    // Kullanıcı ekle
    @Override
    public User save(User user) {

        String sql = """
                INSERT INTO Users
                (username, password_hash, full_name, role, phone, email)
                VALUES (?, ?, ?, ?, ?, ?)
                """;

        try (Connection conn = getOpenConnection();
             PreparedStatement ps = conn.prepareStatement(
                     sql, Statement.RETURN_GENERATED_KEYS)) {

            setUserValues(ps, user);

            if (ps.executeUpdate() > 0) {
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    if (keys.next()) {
                        user.setId(keys.getInt(1));
                        return user;
                    }
                }
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    // Kullanıcı güncelle
    @Override
    public User update(User user) {

        String sql = """
                UPDATE Users SET username=?, password_hash=COALESCE(?,password_hash),
                full_name=?, role=?, phone=?, email=?
                WHERE id=?
                """;

        try (Connection conn = getOpenConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            setUserValues(ps, user);
            ps.setInt(7, user.getId());

            if (ps.executeUpdate() > 0) {
                return user;
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    // Ortak kullanıcı bilgileri
    private void setUserValues(PreparedStatement ps, User user)
            throws SQLException {

        ps.setString(1, user.getUsername());
        ps.setString(2, user.getPassword() == null ? null : Passwords.hash(user.getPassword()));
        ps.setString(3, user.getFullName());
        ps.setString(4, user.getRole());
        ps.setString(5, user.getPhone());
        ps.setString(6, user.getEmail());
    }

    // Kullanıcı sil
    @Override
    public void delete(int id) {

        try (Connection conn = getOpenConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "DELETE FROM Users WHERE id=? AND role<>'ADMIN' AND NOT EXISTS (SELECT 1 FROM Loans WHERE user_id=Users.id) AND NOT EXISTS (SELECT 1 FROM Reservations WHERE user_id=Users.id)")) {

            ps.setInt(1, id);
            if (ps.executeUpdate() != 1) throw new IllegalArgumentException("Ödünç veya rezervasyon geçmişi olan kullanıcı silinemez.");

        } catch (SQLException e) {
            throw new IllegalArgumentException("Kullanıcı silinemedi.", e);
        }
    }

    // ID ile kullanıcı bul
    @Override
    public User findById(int id) {

        try (Connection conn = getOpenConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM Users WHERE id=?")) {

            ps.setInt(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return UserRepositoryFactory.createUserFromResultSet(rs);
                }
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    // Üyenin borcunu güncelle
    public void updateMemberDebt(int userId, double newDebt) {

        String sql = "UPDATE Users SET debt_amount=? WHERE id=? AND role='UYE'";

        try (Connection conn = getOpenConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setDouble(1, newDebt);
            ps.setInt(2, userId);
            ps.executeUpdate();

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}