package com.kutuphane.db;

import java.io.IOException;
import java.sql.*;
import java.nio.file.Files;
import java.nio.file.Path;
import java.net.URISyntaxException;

public class DatabaseManager {

    private static final Path DATABASE = databasePath();
    private static final String URL = "jdbc:sqlite:" + DATABASE;

    private static Path databasePath() {
        String configured = System.getProperty("kutuphane.db");
        if (configured != null) return Path.of(configured).toAbsolutePath().normalize();

        // Maven target/classes ve IntelliJ out/production dizinlerinden proje köküne çık.
        try {
            var location = DatabaseManager.class.getProtectionDomain().getCodeSource().getLocation();
            for (Path dir = Path.of(location.toURI()); dir != null; dir = dir.getParent()) {
                if (Files.isRegularFile(dir.resolve("pom.xml")))
                    return dir.resolve("kutuphane_db.sqlite");
            }
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Proje yolu okunamadı.", e);
        }
        return Path.of("kutuphane_db.sqlite").toAbsolutePath().normalize();
    }

    private static void backupOnce(Connection connection) throws SQLException, IOException {
        Path backup = DATABASE.resolveSibling(DATABASE.getFileName() + ".before-update.bak");
        if (Files.isRegularFile(backup) && Files.size(backup) > 0) return;
        // Yarım kalan yedeğin sonraki açılışta tamamlanmış sayılmasını önle.
        Path temp = Files.createTempFile(DATABASE.getParent(), "kutuphane-", ".bak.tmp");
        try {
            try (var statement = connection.prepareStatement("VACUUM INTO ?")) {
                statement.setString(1, temp.toString());
                statement.execute();
            }
            Files.move(temp, backup);
            System.out.println("Yedek: " + backup);
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    private static DatabaseManager instance;

    private DatabaseManager() {
        System.out.println("SQLite: " + DATABASE);
        boolean existing = DATABASE.toFile().length() > 0;
        try (Connection conn = getConnection()) {
            if (existing) backupOnce(conn);

            conn.setAutoCommit(false);

            try {
                initializeDatabase(conn);
                protectEmails(conn);
                initializeBookCopies(conn);
                migratePasswords(conn);

                conn.commit();

                System.out.println("Veritabanı hazır.");
                System.out.println("Fiziksel kitap kopyaları hazır.");

            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }

        } catch (SQLException | IOException e) {
            throw new IllegalStateException("Veritabanı açılamadı veya yedeklenemedi: " + DATABASE, e);
        }
    }

    // Eski kayıtlardaki çakışmalar açılışı engellemez. Yeni çakışmaları reddet.
    private void protectEmails(Connection conn) throws SQLException {
        try (var stmt = conn.createStatement()) {
            for (String operation : new String[]{"INSERT", "UPDATE OF email"}) {
                boolean insert = operation.equals("INSERT");
                stmt.execute("""
                    CREATE TRIGGER IF NOT EXISTS %s BEFORE %s ON Users
                    WHEN trim(NEW.email) <> '' AND %s
                    EXISTS (SELECT 1 FROM Users WHERE lower(trim(email)) = lower(trim(NEW.email))
                            %s)
                    BEGIN SELECT RAISE(ABORT, 'duplicate_email'); END
                    """.formatted(insert ? "email_insert" : "email_update", operation,
                        insert ? "" : "NEW.email IS NOT OLD.email AND",
                        insert ? "" : "AND id <> OLD.id"));
            }
        }
    }

    // SINGLETON TASARIM DESENİ
    public static synchronized DatabaseManager getInstance() {
        if (instance == null) {
            instance = new DatabaseManager();
        }
        return instance;
    }

    public Connection getConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(URL);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA foreign_keys=ON");
            return connection;
        } catch (SQLException e) {
            connection.close();
            throw e;
        }
    }

    private void migratePasswords(Connection connection) throws SQLException {
        var passwords = new java.util.HashMap<Integer, String>();
        try (var statement = connection.createStatement();
             var rows = statement.executeQuery("SELECT id,password_hash FROM Users")) {
            while (rows.next()) {
                String old = rows.getString("password_hash");
                if (!Passwords.isEncoded(old)) passwords.put(rows.getInt("id"), old);
            }
        }
        try (var update = connection.prepareStatement("UPDATE Users SET password_hash=? WHERE id=?")) {
            for (var password : passwords.entrySet()) {
                update.setString(1, Passwords.hash(password.getValue()));
                update.setInt(2, password.getKey());
                update.addBatch();
            }
            if (!passwords.isEmpty()) update.executeBatch();
        }
    }

    private void initializeDatabase(Connection conn)
            throws SQLException {

        try (Statement stmt = conn.createStatement()) {

            // Kullanıcılar
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS Users (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    username TEXT UNIQUE NOT NULL,
                    password_hash TEXT NOT NULL,
                    full_name TEXT NOT NULL,
                    role TEXT NOT NULL,
                    debt_amount REAL DEFAULT 0,
                    phone TEXT,
                    email TEXT
                )
                """);

            // Kitaplar
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS Books (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    title TEXT NOT NULL,
                    author TEXT NOT NULL,
                    publisher TEXT,
                    publication_year INTEGER,
                    isbn TEXT UNIQUE,
                    total_quantity INTEGER NOT NULL,
                    available_quantity INTEGER NOT NULL,
                    category_id INTEGER,
                    location TEXT,
                    category TEXT
                )
                """);

            // Fiziksel kitap kopyaları
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS BookCopies (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    book_id INTEGER NOT NULL,
                    status TEXT NOT NULL DEFAULT 'AVAILABLE',
                    FOREIGN KEY (book_id) REFERENCES Books(id)
                )
                """);

            // Ödünç kayıtları
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS Loans (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    book_id INTEGER NOT NULL,
                    user_id INTEGER NOT NULL,
                    copy_id INTEGER,
                    loan_date DATE NOT NULL,
                    due_date DATE NOT NULL,
                    return_date DATE,
                    fine_amount REAL DEFAULT 0,
                    FOREIGN KEY (book_id) REFERENCES Books(id),
                    FOREIGN KEY (user_id) REFERENCES Users(id),
                    FOREIGN KEY (copy_id) REFERENCES BookCopies(id)
                )
                """);

            // Rezervasyonlar
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS Reservations (
                    id INTEGER PRIMARY KEY AUTOINCREMENT,
                    user_id INTEGER NOT NULL,
                    book_id INTEGER NOT NULL,
                    copy_id INTEGER,
                    reservation_date TEXT DEFAULT CURRENT_TIMESTAMP,
                    status TEXT DEFAULT 'WAITING',
                    FOREIGN KEY (user_id) REFERENCES Users(id),
                    FOREIGN KEY (book_id) REFERENCES Books(id),
                    FOREIGN KEY (copy_id) REFERENCES BookCopies(id)
                )
                """);

            // Sistem ayarları
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS Settings (
                    id INTEGER PRIMARY KEY CHECK (id = 1),
                    max_loans INTEGER DEFAULT 5,
                    loan_days INTEGER DEFAULT 14,
                    daily_fine REAL DEFAULT 2
                )
                """);

            stmt.execute("""
                INSERT OR IGNORE INTO Settings
                (id, max_loans, loan_days, daily_fine)
                VALUES (1, 5, 14, 2)
                """);

            stmt.execute("""
                INSERT OR IGNORE INTO Users
                (username, password_hash, full_name, role)
                VALUES ('admin', 'pass123', 'Sistem Yöneticisi', 'ADMIN')
                """);
        }

        addColumn(conn, "Users", "phone", "TEXT");
        addColumn(conn, "Users", "email", "TEXT");
        addColumn(conn, "Books", "category", "TEXT");
        addColumn(conn, "Loans", "copy_id",
                "INTEGER REFERENCES BookCopies(id)");
    }

    // Eski kitapları fiziksel kopyalara dönüştür
    private void initializeBookCopies(Connection conn)
            throws SQLException {

        String sql = """
                SELECT b.id, b.total_quantity,
                (SELECT COUNT(*) FROM BookCopies c
                 WHERE c.book_id = b.id) AS copy_count
                FROM Books b
                """;

        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(sql);
             PreparedStatement insert = conn.prepareStatement(
                     "INSERT INTO BookCopies (book_id, status) VALUES (?, 'AVAILABLE')")) {

            while (rs.next()) {

                int bookId = rs.getInt("id");
                int total = rs.getInt("total_quantity");
                int existing = rs.getInt("copy_count");

                for (int i = existing; i < total; i++) {
                    insert.setInt(1, bookId);
                    insert.executeUpdate();
                }
            }
        }

        // Eski aktif ödünç kayıtlarını kopyalarla eşleştir
        String loanSql = """
                SELECT id, book_id FROM Loans
                WHERE return_date IS NULL AND copy_id IS NULL
                ORDER BY id
                """;

        try (Statement stmt = conn.createStatement();
             ResultSet rs = stmt.executeQuery(loanSql)) {

            while (rs.next()) {

                int loanId = rs.getInt("id");
                int bookId = rs.getInt("book_id");

                int copyId = findAvailableCopy(conn, bookId);

                if (copyId == -1) {
                    throw new SQLException(
                            "Ödünç kaydı için uygun kopya bulunamadı: " + loanId);
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE BookCopies SET status='LOANED' WHERE id=?")) {

                    ps.setInt(1, copyId);
                    ps.executeUpdate();
                }

                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE Loans SET copy_id=? WHERE id=?")) {

                    ps.setInt(1, copyId);
                    ps.setInt(2, loanId);
                    ps.executeUpdate();
                }
            }
        }

        // Mevcut stok bilgisini fiziksel kopyalarla eşitle
        try (Statement stmt = conn.createStatement()) {

            stmt.executeUpdate("""
                UPDATE Books SET available_quantity = (
                    SELECT COUNT(*) FROM BookCopies
                    WHERE BookCopies.book_id = Books.id
                    AND status = 'AVAILABLE'
                )
                """);

            // Aynı kopyanın iki aktif ödünç kaydı olmasını engelle
            stmt.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS unique_active_copy
                ON Loans(copy_id)
                WHERE return_date IS NULL
                AND copy_id IS NOT NULL
                """);
            stmt.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS unique_active_reservation
                ON Reservations(user_id,book_id) WHERE status IN ('WAITING','ASSIGNED')
                """);
            stmt.execute("""
                CREATE UNIQUE INDEX IF NOT EXISTS unique_reserved_copy
                ON Reservations(copy_id) WHERE status='ASSIGNED'
                """);
        }
    }

    // Raftaki fiziksel kopyayı bul
    private int findAvailableCopy(Connection conn, int bookId)
            throws SQLException {

        String sql = """
                SELECT id FROM BookCopies
                WHERE book_id=? AND status='AVAILABLE'
                ORDER BY id LIMIT 1
                """;

        try (PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setInt(1, bookId);

            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return rs.getInt("id");
                }
            }
        }

        return -1;
    }

    // Eski tablolara eksik sütunları ekle
    private void addColumn(Connection conn, String table,
                           String column, String type)
            throws SQLException {

        try (Statement stmt = conn.createStatement()) {

            try (ResultSet rs = stmt.executeQuery(
                    "PRAGMA table_info(" + table + ")")) {

                while (rs.next()) {
                    if (column.equalsIgnoreCase(rs.getString("name"))) {
                        return;
                    }
                }
            }

            stmt.execute("ALTER TABLE " + table
                    + " ADD COLUMN " + column + " " + type);
        }
    }
}