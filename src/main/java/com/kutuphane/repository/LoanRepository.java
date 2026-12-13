package com.kutuphane.repository;

import com.kutuphane.model.Loan;
import com.kutuphane.model.BookCopy;
import com.kutuphane.db.DatabaseManager;

import java.sql.*;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public class LoanRepository implements IBaseRepository<Loan> {

    private final BookCopyRepository copyRepository =
            new BookCopyRepository();

    private final BookRepository bookRepository =
            new BookRepository();

    private final LateFeePolicy feePolicy;
    private final SettingsRepository settings = new SettingsRepository();

    public LoanRepository() {
        this(LateFeePolicy.daily());
    }

    public LoanRepository(LateFeePolicy feePolicy) {
        this.feePolicy = feePolicy;
    }

    private Connection getConnection() throws SQLException {
        return DatabaseManager.getInstance().getConnection();
    }

    // Ödünç nesnesi oluştur
    private void validateBorrower(Loan loan, Connection connection) throws SQLException {
        var rules = settings.read(connection);
        LocalDate start = LocalDate.parse(loan.getLoanDate());
        LocalDate due = LocalDate.parse(loan.getDueDate());
        if (!due.isAfter(start) || due.isAfter(start.plusDays(rules.loanDays())))
            throw new SQLException("İade tarihi ödünç süresine uygun değil.");
        try (var ps = connection.prepareStatement("""
                SELECT role,(SELECT COUNT(*) FROM Loans WHERE user_id=u.id AND return_date IS NULL) AS active
                FROM Users u WHERE id=?
                """)) {
            ps.setInt(1, loan.getUserId());
            try (var row = ps.executeQuery()) {
                if (!row.next() || !"UYE".equals(row.getString("role")) || row.getInt("active") >= rules.maxLoans())
                    throw new SQLException("Üye ödünç almaya uygun değil veya ödünç sınırına ulaştı.");
            }
        }
    }

    private double returnFee(Connection connection, int loanId, String today) throws SQLException {
        try (var ps = connection.prepareStatement(
                "SELECT CAST(julianday(?) - julianday(due_date) AS INTEGER) FROM Loans WHERE id=?")) {
            ps.setString(1, today);
            ps.setInt(2, loanId);
            try (var row = ps.executeQuery()) {
                if (!row.next()) throw new SQLException("Ödünç kaydı bulunamadı.");
                return feePolicy.calculate(row.getInt(1), settings.read(connection).dailyFine());
            }
        }
    }

    private Loan createLoan(ResultSet rs) throws SQLException {

        Loan loan = new Loan(
                rs.getInt("id"),
                rs.getInt("book_id"),
                rs.getInt("user_id"),
                rs.getString("loan_date"),
                rs.getString("due_date"),
                rs.getString("return_date")
        );

        loan.setCopyId(rs.getInt("copy_id"));

        return loan;
    }

    @Override
    public List<Loan> findAll() {
        return listLoans("SELECT * FROM Loans");
    }

    // Aktif ödünç kayıtları
    public List<Loan> findAllActiveLoans() {
        return listLoans(
                "SELECT * FROM Loans WHERE return_date IS NULL");
    }

    private List<Loan> listLoans(String sql) {

        List<Loan> loans = new ArrayList<>();

        try (Connection conn = getConnection();
             Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql)) {

            while (rs.next()) {
                loans.add(createLoan(rs));
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return loans;
    }

    @Override
    public Loan findById(int id) {

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "SELECT * FROM Loans WHERE id=?")) {

            ps.setInt(1, id);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) return createLoan(rs);
            }

        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    // Kitap ödünç verme
    @Override
    public Loan save(Loan loan) {

        try (Connection conn = getConnection()) {

            conn.setAutoCommit(false);

            try {

                validateBorrower(loan, conn);
                int reservationId = 0;
                int reservedCopy = 0;
                try (var ps = conn.prepareStatement("""
                        SELECT id,copy_id FROM Reservations
                        WHERE user_id=? AND book_id=? AND status='ASSIGNED'
                        """)) {
                    ps.setInt(1, loan.getUserId());
                    ps.setInt(2, loan.getBookId());
                    try (var row = ps.executeQuery()) {
                        if (row.next()) {
                            reservationId = row.getInt(1);
                            reservedCopy = row.getInt(2);
                        }
                    }
                }
                // Önce bekleyen taleplere kopya ayrılmalı.
                if (reservationId == 0) {
                    try (var pending = conn.prepareStatement(
                            "SELECT 1 FROM Reservations WHERE book_id=? AND status='WAITING' LIMIT 1")) {
                        pending.setInt(1, loan.getBookId());
                        try (var row = pending.executeQuery()) {
                            if (row.next()) {
                                conn.rollback();
                                return null;
                            }
                        }
                    }
                }
                BookCopy copy = reservationId == 0
                        ? copyRepository.findAvailableCopy(loan.getBookId(), conn)
                        : copyRepository.findById(reservedCopy, conn);
                String previous = reservationId == 0 ? "AVAILABLE" : "RESERVED";

                // STATE TASARIM DESENİ
                if (copy == null || copy.getBookId() != loan.getBookId()
                        || !(reservationId == 0 ? copy.borrow() : copy.borrowReserved())) {
                    throw new SQLException(
                            "Ödünç verilebilir kopya yok.");
                }

                if (!copyRepository.updateStatus(
                        copy, previous, conn)) {

                    throw new SQLException(
                            "Kopya durumu değiştirilemedi.");
                }

                String sql = """
                        INSERT INTO Loans
                        (book_id, user_id, copy_id,
                         loan_date, due_date)
                        VALUES (?, ?, ?, ?, ?)
                        """;

                try (PreparedStatement ps = conn.prepareStatement(
                        sql, Statement.RETURN_GENERATED_KEYS)) {

                    ps.setInt(1, loan.getBookId());
                    ps.setInt(2, loan.getUserId());
                    ps.setInt(3, copy.getId());
                    ps.setString(4, loan.getLoanDate());
                    ps.setString(5, loan.getDueDate());

                    ps.executeUpdate();

                    try (ResultSet keys = ps.getGeneratedKeys()) {

                        if (!keys.next()) {
                            throw new SQLException(
                                    "Ödünç ID alınamadı.");
                        }

                        loan.setId(keys.getInt(1));
                    }
                }

                if (reservationId != 0) {
                    try (var ps = conn.prepareStatement("UPDATE Reservations SET status='FULFILLED' WHERE id=?")) {
                        ps.setInt(1, reservationId);
                        ps.executeUpdate();
                    }
                }
                bookRepository.updateStock(loan.getBookId(), conn);

                conn.commit();

                loan.setCopyId(copy.getId());

                return loan;

            } catch (SQLException e) {

                conn.rollback();
                throw e;
            }

        } catch (SQLException e) {

            e.printStackTrace();
            return null;
        }
    }

    // Kitap iade alma
    public boolean completeLoan(int loanId) {

        try (Connection conn = getConnection()) {

            conn.setAutoCommit(false);

            try {

                int copyId;
                int bookId;

                String sql = """
                        SELECT book_id, copy_id FROM Loans
                        WHERE id=? AND return_date IS NULL
                        """;

                try (PreparedStatement ps =
                             conn.prepareStatement(sql)) {

                    ps.setInt(1, loanId);

                    try (ResultSet rs = ps.executeQuery()) {

                        if (!rs.next()) {
                            throw new SQLException(
                                    "Aktif ödünç kaydı bulunamadı.");
                        }

                        bookId = rs.getInt("book_id");
                        copyId = rs.getInt("copy_id");
                    }
                }

                BookCopy copy =
                        copyRepository.findById(copyId, conn);

                // STATE TASARIM DESENİ
                if (copy == null
                        || copy.getBookId() != bookId
                        || !copy.returnBook()) {

                    throw new SQLException(
                            "Kitap iade alınamaz.");
                }

                if (!copyRepository.updateStatus(
                        copy, "LOANED", conn)) {

                    throw new SQLException(
                            "Kopya durumu güncellenemedi.");
                }

                String today = LocalDate.now().toString();
                double fee = returnFee(conn, loanId, today);
                try (PreparedStatement ps = conn.prepareStatement("""
                        UPDATE Loans
                        SET return_date=?, fine_amount=?
                        WHERE id=? AND return_date IS NULL
                        """)) {

                    ps.setString(1, today);
                    ps.setDouble(2, fee);
                    ps.setInt(3, loanId);

                    if (ps.executeUpdate() != 1) {
                        throw new SQLException(
                                "İade işlemi başarısız.");
                    }
                }

                try (var ps = conn.prepareStatement("""
                        UPDATE Users SET debt_amount=COALESCE(debt_amount,0)+?
                        WHERE id=(SELECT user_id FROM Loans WHERE id=?)
                        """)) {
                    ps.setDouble(1, fee);
                    ps.setInt(2, loanId);
                    ps.executeUpdate();
                }
                bookRepository.updateStock(bookId, conn);

                conn.commit();
                return true;

            } catch (SQLException e) {

                conn.rollback();
                throw e;
            }

        } catch (SQLException e) {

            e.printStackTrace();
            return false;
        }
    }

    // Teslim tarihini güncelle
    @Override
    public Loan update(Loan loan) {

        String sql = """
                UPDATE Loans SET due_date=?
                WHERE id=? AND return_date IS NULL
                  AND date(?) > date(loan_date)
                  AND date(?) <= date(loan_date, '+' || (SELECT loan_days FROM Settings WHERE id=1) || ' days')
                """;

        if (loan.getDueDate() == null) return null;
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            String due = LocalDate.parse(loan.getDueDate()).toString();
            ps.setString(3, due);
            ps.setString(4, due);
            ps.setString(1, due);
            ps.setInt(2, loan.getId());

            if (ps.executeUpdate() == 1) {
                return findById(loan.getId());
            }

        } catch (java.time.format.DateTimeParseException e) {
            return null;
        } catch (SQLException e) {
            e.printStackTrace();
        }

        return null;
    }

    @Override
    public void delete(int id) {

        String sql = """
                DELETE FROM Loans
                WHERE id=? AND return_date IS NOT NULL
                """;

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, id);
            ps.executeUpdate();

        } catch (SQLException e) {
            e.printStackTrace();
        }
    }
}