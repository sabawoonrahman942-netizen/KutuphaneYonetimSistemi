# PRJ-1 · Kütüphane Yönetim Sistemi

Kırklareli Üniversitesi Yazılım Mimarisi ve Tasarımı dönem projesi. Üyeler katalogda arama yapar, kendi ödünçlerini, iade geçmişini ve gecikme cezalarını görür, rezervasyon talebi oluşturur. Personel üyeleri, kitapları ve fiziksel kopyaları yönetir, ödünç verir, iade alır ve rezervasyonları kopyalarla eşleştirir.

## Kurulum ve çalıştırma

Bu projeyi Windows, macOS veya Linux'ta çalıştırmak için JDK 23 ve Maven 3.9 veya üzeri gerekir. `mvn -version` çıktısında Maven'ın Java 23 kullandığını kontrol edin. JavaFX 22 ve SQLite JDBC bağımlılıklarını Maven indirir.

```powershell
git clone https://github.com/sabawoonrahman942-netizen/KutuphaneYonetimSistemi.git
cd KutuphaneYonetimSistemi
java -version
mvn -version
mvn javafx:run
```

Proje zaten bilgisayarınızdaysa `pom.xml` dosyasının bulunduğu klasörde `mvn javafx:run` komutunu çalıştırın.

Uygulama, çalışma klasöründe `kutuphane_db.sqlite` dosyasını ve tabloları ilk çalıştırmada oluşturur. İlk yerel yönetici hesabı `admin` / `pass123` ile açılır. Varsayılan parolayla girişte, ana ekran açılmadan önce en az 8 karakterli yeni parola belirlenmelidir. Yönetici **Üyeler** ekranından personel ve üye hesabı, personel ise üye hesabı oluşturabilir. Kullanıcı adı, kayıtlı e-posta veya üye/kullanıcı numarası ile giriş yapılabilir. Kullanıcı numarası personel ekranındaki **ID** sütununda görünür.

## Roller ve işlemler

| Rol | Yetkiler |
|---|---|
| Üye | Katalogda arama, kendi profilini düzenleme, kendi ödünç, ceza ve iade kayıtlarını görme, rezervasyon oluşturma ve iptal |
| Personel | Üye ve katalog CRUD, üye ödünç detayı, fiziksel envanter yönetimi, ödünç/iade, rezervasyona kopya ayırma, sistem ayarları |
| Yönetici | Personel yetkileri ve personel hesaplarının yönetimi |

**Envanter ve Ayarlar** ekranında fiziksel kopyalar, rezervasyon sırası ve ödünç kuralları yönetilir. İade sırasında gecikme gün sayısı sistem tarihinden hesaplanır, günlük ceza ile çarpılır ve tutar ödünç kaydına yazılır. Rezervasyona ayrılmış kopya yalnızca talebin sahibi için ödünce açılır. İptalde ayrılan kopya rafa döner. İşlem geçmişi olan kitap veya kullanıcı silinemez.

## Mimari ve diyagramlar

JavaFX kontrolcüleri ve görünümleri kullanıcı etkileşimini yönetir. Repository sınıfları SQLite erişimini yürütür. Model sınıfları kullanıcıları, kitapları, kopyaları ve kopya durumlarını temsil eder. [Use Case, ER, sınıf ve sıralama diyagramları ile desen açıklamaları](MIMARI.md).

| Tasarım deseni | Projedeki görevi |
|---|---|
| Singleton | `DatabaseManager` için tek bir örnek sağlar. |
| Factory | `UserRepositoryFactory` ile role göre Member veya Librarian nesnesi üretir. |
| State | Fiziksel kitap kopyasının durumunu ve durum geçişlerini yönetir. |
| Observer | Rezervasyon ve kopya işlemleri tamamlandığında ilgili listeleri yeniler. |
| Facade | `CirculationFacade` üzerinden rezervasyon ve kopya işlemlerini tek noktadan yürütür. |
| Strategy | `LateFeePolicy` ile gecikme cezası hesabını ödünç işleminin veritabanı kodundan ayırır. |

## ER diyagramı

```mermaid
erDiagram
    USERS ||--o{ LOANS : alir
    USERS ||--o{ RESERVATIONS : talep_eder
    BOOKS ||--o{ BOOK_COPIES : icerir
    BOOKS ||--o{ LOANS : kaydedilir
    BOOKS ||--o{ RESERVATIONS : istenir
    BOOK_COPIES o|--o{ LOANS : odunc_verilir
    BOOK_COPIES o|--o{ RESERVATIONS : ayrilir
    SETTINGS
```

Her ödünç ve rezervasyon kaydı bir üyeye ve bir kitaba bağlıdır. Henüz eşleştirilmemiş rezervasyonlarda ve eski ödünç kayıtlarında kopya bağlantısı boş olabilir. `Settings` sistem ayarlarını bağımsız bir tabloda saklar. [Sütunları, birincil ve yabancı anahtarları içeren ayrıntılı ER diyagramı](MIMARI.md#veritabanı-ilişkileri).

## Örnek kullanım akışı

1. Yönetici olarak giriş yapın ve **Üyeler** ekranından bir üye oluşturun.
2. Personel veya yönetici hesabıyla katalog kaydını ve ödünç verilebilecek fiziksel kopyayı hazırlayın.
3. Üye hesabıyla **Kitap Kataloğu** ekranında kitabı bulup rezervasyon oluşturun.
4. Personel hesabıyla **Envanter ve Ayarlar** ekranında rezervasyona uygun kopyayı ayırın ve aynı üyeye ödünç verin.
5. Üye hesabıyla **Ödünçlerim** ekranında aktif ödüncü görün. Personel iadeyi kaydettikten sonra aynı kayıt iade geçmişinde görünür.

## Ekip · Grup 30

- [Fazl Rahman Sabawoon](https://github.com/sabawoonrahman942-netizen)
- [Efe Aça](https://github.com/oddwickgames)

[GitHub deposu](https://github.com/sabawoonrahman942-netizen/KutuphaneYonetimSistemi)

## Güncelleme ve test

Uygulamayı kapatıp mevcut SQLite dosyasını yedekleyin. Eski verileri kullanmak için aynı çalışma klasöründen başlatın. Bekleyen talepler için önce Envanter ve Ayarlar ekranından sırasıyla kopya ayırın.

`mvn test` komutu geçici bir SQLite dosyasında çalışır, gerçek `kutuphane_db.sqlite` dosyasına dokunmaz. Testler şunları sınar:

- `LibraryTest`: e-posta tekilliği, rezervasyon sırası, yetki, iade ve ceza kuralları
- `BookCopyStateTest`: State deseni ile fiziksel kopyanın ödünç, iade, rezervasyon, kayıp ve hasar geçişleri
- `DesignPatternTest`: Singleton, Factory ve Strategy desenleri, sistem ayarlarının kaydı ve parolaların tuzlu özet olarak saklanması

[Mimari rapor ve diyagramlar](MIMARI.md) tasarım gerekçelerini içerir.
