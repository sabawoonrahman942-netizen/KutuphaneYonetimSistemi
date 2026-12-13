import com.kutuphane.db.DatabaseManager;
import com.kutuphane.db.Passwords;
import com.kutuphane.model.Librarian;
import com.kutuphane.model.Member;
import com.kutuphane.repository.LateFeePolicy;
import com.kutuphane.repository.SettingsRepository;
import com.kutuphane.repository.UserRepositoryFactory;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import java.nio.file.Files;

/**
 * Singleton, Factory ve Strategy desenleri ile ayar ve parola kurallarını sınar.
 */
class DesignPatternTest {

    @BeforeAll static void setup() throws Exception {
        // Testler gerçek kutuphane_db.sqlite dosyasına dokunmamalı.
        if (System.getProperty("kutuphane.db") == null) {
            var db = Files.createTempFile("prj1-", ".sqlite");
            db.toFile().deleteOnExit();
            System.setProperty("kutuphane.db", db.toString());
        }
    }

    @Test void databaseManagerIsSingleton() {
        assertSame(DatabaseManager.getInstance(), DatabaseManager.getInstance());
    }

    @Test void factoryCreatesUserForEachRole() {
        var member = UserRepositoryFactory.createUser(1, "uye1", null, "Üye", "UYE", 4.5);
        assertInstanceOf(Member.class, member);
        assertEquals("UYE", member.getRole());
        assertFalse(member.isStaff());

        var staff = UserRepositoryFactory.createUser(2, "personel1", null, "Personel", "PERSONEL", 0);
        assertInstanceOf(Librarian.class, staff);
        assertEquals("PERSONEL", staff.getRole());
        assertTrue(staff.isStaff());
        assertFalse(staff.canManagePersonnel());

        var admin = UserRepositoryFactory.createUser(3, "yonetici1", null, "Yönetici", "ADMIN", 0);
        assertInstanceOf(Librarian.class, admin);
        assertEquals("ADMIN", admin.getRole());
        assertTrue(admin.canManagePersonnel());
    }

    @Test void factoryRejectsUnknownRole() {
        assertThrows(IllegalArgumentException.class,
                () -> UserRepositoryFactory.createUser(4, "x", null, "X", "MISAFIR", 0));
    }

    @Test void dailyFeeIsRoundedToCents() {
        assertEquals(1.0, LateFeePolicy.daily().calculate(3, 0.333));
        assertEquals(0.0, LateFeePolicy.daily().calculate(0, 5));
    }

    @Test void settingsRulesRejectInvalidValues() {
        assertDoesNotThrow(() -> new SettingsRepository.Rules(1, 1, 0));
        assertThrows(IllegalArgumentException.class, () -> new SettingsRepository.Rules(1, 0, 1));
        assertThrows(IllegalArgumentException.class, () -> new SettingsRepository.Rules(1, 1, -0.5));
        assertThrows(IllegalArgumentException.class, () -> new SettingsRepository.Rules(1, 1, Double.NaN));
    }

    @Test void settingsAreSavedAndRead() throws Exception {
        var repo = new SettingsRepository();
        var original = repo.read();
        try {
            var changed = new SettingsRepository.Rules(original.maxLoans() + 1, original.loanDays() + 2, 7.25);
            repo.save(changed);
            assertEquals(changed, repo.read());
        } finally {
            repo.save(original);
        }
        assertEquals(original, repo.read());
    }

    @Test void passwordsAreSaltedHashes() {
        String first = Passwords.hash("gizli-parola");
        String second = Passwords.hash("gizli-parola");
        assertNotEquals("gizli-parola", first);
        assertNotEquals(first, second, "Her parola farklı tuzla saklanmalı");
        assertTrue(Passwords.matches("gizli-parola", first));
        assertTrue(Passwords.matches("gizli-parola", second));
        assertFalse(Passwords.matches("yanlis-parola", first));
        assertFalse(Passwords.matches("gizli-parola", "duz-metin"));
    }
}
