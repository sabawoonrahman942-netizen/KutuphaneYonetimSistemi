import com.kutuphane.db.DatabaseManager;
import com.kutuphane.repository.*;
import com.kutuphane.model.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;
import java.sql.SQLException;
import java.time.LocalDate;

class LibraryTest {
    @BeforeAll static void setup() throws Exception {
        var db = Files.createTempFile("prj1-", ".sqlite");
        db.toFile().deleteOnExit();
        System.setProperty("kutuphane.db", db.toString());
    }

    @Test void uniqueEmail() throws Exception {
        try (var c = DatabaseManager.getInstance().getConnection(); var s = c.createStatement()) {
            c.setAutoCommit(false);
            String insert = "INSERT INTO Users(username,password_hash,full_name,role,email) VALUES ";
            s.execute(insert + "('a','x','A','UYE','a@example.org'),('b','x','B','UYE',''),('c','x','C','UYE','')");
            assertThrows(SQLException.class, () -> s.execute(insert+"('d','x','D','UYE',' A@EXAMPLE.ORG ')"));
            assertThrows(SQLException.class, () -> s.execute("UPDATE Users SET email='a@example.org' WHERE username='b'"));
            c.rollback();
        }
    }

    @Test void queueAndReturn() throws Exception {
        var users = new UserRepository();
        var admin = users.authenticate("admin","pass123");
        assertNotNull(admin);
        for (String name : new String[]{"bir","iki"})
            assertNotNull(users.save(new Member(0,name,"12345678",name,0)));
        var first = users.authenticate("bir","12345678");
        var second = users.authenticate("iki","12345678");
        var book = new Book(0,"Deneme","Yazar","9789750000001","Yayın",2020,1,"A");
        book.setCategory("Roman");
        assertNotNull(new BookRepository().save(book));
        var f = new CirculationFacade();
        int[] changes = {0};
        f.addObserver(() -> changes[0]++);
        f.request(first,book.getId());
        f.request(second,book.getId());
        assertEquals(2,changes[0]);
        int a = f.reservations(first).get(0).id();
        int b = f.reservations(second).get(0).id();
        assertThrows(IllegalArgumentException.class, () -> f.assign(admin,b));
        var repo = new LoanRepository();
        var today = LocalDate.now();
        var loan = new Loan(0,book.getId(),second.getId(),today.toString(),today.plusDays(1).toString(),null);
        assertNull(repo.save(loan));
        f.assign(admin,a);
        assertThrows(IllegalArgumentException.class, () -> f.cancel(second,a));
        f.cancel(first,a);
        f.assign(admin,b);
        assertNotNull(repo.save(loan));
        assertTrue(repo.completeLoan(loan.getId()));
        assertEquals(1,new MemberRepository().findCatalog().get(0).available());
    }

    @Test void passwordChange() {
        var users = new UserRepository();
        assertNotNull(users.save(new Member(0,"profil","old-pass","Profil",0)));
        var user = users.authenticate("profil","old-pass");
        user.setPassword("new-pass");
        assertNotNull(users.update(user));
        assertNull(users.authenticate("profil","old-pass"));
        assertNotNull(users.authenticate("profil","new-pass"));
    }

    @Test void alternativePolicy() {
        LateFeePolicy capped = (days, rate) -> Math.min(50.0, LateFeePolicy.daily().calculate(days, rate));
        assertEquals(50.0, capped.calculate(20,5));
        assertEquals(100.0, LateFeePolicy.daily().calculate(20,5));
    }

    @Test void fines() {
        assertEquals(0.0,LateFeePolicy.daily().calculate(-1,3));
        assertEquals(12.5,LateFeePolicy.daily().calculate(5,2.5));
        assertThrows(IllegalArgumentException.class, () -> new SettingsRepository.Rules(0,1,2));
    }

    @Test void memberListIncludesIdentity() throws Exception {
        var users = new UserRepository();
        var member = users.save(new Member(0, "deniz", "test-pass", "Deniz Kaya", 0));
        assertNotNull(member);
        var loaded = users.findMembers().stream()
                .filter(u -> u.getId() == member.getId()).findFirst().orElseThrow();
        assertEquals("Deniz Kaya", loaded.getFullName());
        assertEquals("deniz", loaded.getUsername());
    }

    @Test void staffExcludedFromBorrowers() throws Exception {
        var users = new UserRepository();
        var staff = users.save(new Librarian(0, "gorevli", "test-pass", "Görevli"));
        assertNotNull(staff);
        assertTrue(users.findAll().stream().anyMatch(u -> "ADMIN".equals(u.getRole())));
        assertTrue(users.findMembers().stream().allMatch(u -> "UYE".equals(u.getRole())));
    }

    @Test void rolePermissions() {
        var admin = UserRepositoryFactory.createUser(1, "yonetici", null, "A", "ADMIN", 0);
        var staff = new Librarian(2, "personel", null, "P");
        var member = new Member(3, "uye", null, "U", 0);
        assertTrue(admin.canManagePersonnel());
        assertTrue(staff.isStaff());
        assertFalse(staff.canManagePersonnel());
        assertFalse(member.isStaff());
        assertFalse(member.canManagePersonnel());
        assertThrows(IllegalArgumentException.class, () -> new CirculationFacade().assign(member, 1));
    }

    @Test void updateUsesStoredLoanDate() throws Exception {
        var member = new UserRepository().save(new Member(0, "sure", "test-pass", "Süre", 0));
        var book = new Book(0, "Zaman", "Yazar", "9789750000002", "Yayın", 2020, 1, "B");
        book.setCategory("Roman");
        assertNotNull(new BookRepository().save(book));
        var repo = new LoanRepository();
        var start = LocalDate.now();
        var limit = start.plusDays(new SettingsRepository().read().loanDays());
        var loan = new Loan(0, book.getId(), member.getId(), start.toString(), start.plusDays(1).toString(), null);
        assertNotNull(repo.save(loan));
        loan.setDueDate(limit.toString());
        assertNotNull(repo.update(loan));
        loan.setLoanDate(start.plusDays(1).toString());
        for (String invalid : new String[]{start.toString(), limit.plusDays(1).toString(), "2026-02-30", null}) {
            loan.setDueDate(invalid);
            assertNull(repo.update(loan));
            assertEquals(limit.toString(), repo.findById(loan.getId()).getDueDate());
        }
        assertTrue(repo.completeLoan(loan.getId()));
    }
}
