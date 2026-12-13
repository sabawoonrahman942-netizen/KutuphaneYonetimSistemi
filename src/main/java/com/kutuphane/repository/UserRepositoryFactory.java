package com.kutuphane.repository;

import com.kutuphane.model.*;
import java.sql.ResultSet;
import java.sql.SQLException;

public class UserRepositoryFactory {

    public static User createUser(int id, String username,
                                  String password, String name,
                                  String role, double debt) {

        User user = switch (role) {
            case "UYE" -> new Member(id, username, password, name, debt);
            case "PERSONEL", "ADMIN" ->
                    new Librarian(id, username, password, name);
            default -> throw new IllegalArgumentException("Geçersiz rol");
        };
        user.setRole(role);
        return user;
    }

    public static User createUserFromResultSet(ResultSet rs)
            throws SQLException {

        User user = createUser(
                rs.getInt("id"),
                rs.getString("username"),
                null,
                rs.getString("full_name"),
                rs.getString("role"),
                rs.getDouble("debt_amount")
        );

        user.setPhone(rs.getString("phone"));
        user.setEmail(rs.getString("email"));

        return user;
    }
}