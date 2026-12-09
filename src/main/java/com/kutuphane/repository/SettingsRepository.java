package com.kutuphane.repository;

import com.kutuphane.db.DatabaseManager;
import java.sql.*;

public class SettingsRepository {
    public record Rules(int maxLoans, int loanDays, double dailyFine) {
        public Rules {
            if (maxLoans < 1 || loanDays < 1 || !Double.isFinite(dailyFine) || dailyFine < 0)
                throw new IllegalArgumentException("Limit ve süre pozitif, ceza sıfır veya pozitif olmalıdır.");
        }
    }

    public Rules read() throws SQLException {
        try (var connection = DatabaseManager.getInstance().getConnection()) {
            return read(connection);
        }
    }

    public Rules read(Connection connection) throws SQLException {
        try (var statement = connection.createStatement();
             var row = statement.executeQuery("SELECT * FROM Settings WHERE id=1")) {
            if (!row.next()) throw new SQLException("Sistem ayarları bulunamadı.");
            return new Rules(row.getInt("max_loans"), row.getInt("loan_days"), row.getDouble("daily_fine"));
        }
    }

    public void save(Rules rules) throws SQLException {
        try (var connection = DatabaseManager.getInstance().getConnection();
             var statement = connection.prepareStatement(
                     "UPDATE Settings SET max_loans=?, loan_days=?, daily_fine=? WHERE id=1")) {
            statement.setInt(1, rules.maxLoans());
            statement.setInt(2, rules.loanDays());
            statement.setDouble(3, rules.dailyFine());
            if (statement.executeUpdate() != 1) throw new SQLException("Ayarlar kaydedilemedi.");
        }
    }
}