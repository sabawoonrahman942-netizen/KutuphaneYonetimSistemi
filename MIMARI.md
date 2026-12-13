# PRJ-1 Mimari ve Tasarım

## Kullanım senaryoları

![Kullanım senaryoları](UseCase.svg)

[PlantUML kaynağı](UseCase.puml) · Yönetici, personelin bütün işlemlerini yapabilir. Üye yalnızca kendi kayıtlarına erişir.

## Veritabanı ilişkileri

```mermaid
erDiagram
    USERS ||--o{ LOANS : alir
    USERS ||--o{ RESERVATIONS : talep_eder
    BOOKS ||--o{ BOOK_COPIES : icerir
    BOOKS ||--o{ LOANS : konu_olur
    BOOKS ||--o{ RESERVATIONS : konu_olur
    BOOK_COPIES o|--o{ LOANS : kullanilir
    BOOK_COPIES o|--o{ RESERVATIONS : ayrilir
    USERS {
        integer id PK
        text username UK
        text password_hash
        text full_name
        text role
        real debt_amount
        text phone
        text email
    }
    BOOKS {
        integer id PK
        text title
        text author
        text publisher
        integer publication_year
        text isbn UK
        integer total_quantity
        integer available_quantity
        integer category_id
        text location
        text category
    }
    BOOK_COPIES {
        integer id PK
        integer book_id FK
        text status
    }
    LOANS {
        integer id PK
        integer book_id FK
        integer user_id FK
        integer copy_id FK
        date loan_date
        date due_date
        date return_date
        real fine_amount
    }
    RESERVATIONS {
        integer id PK
        integer user_id FK
        integer book_id FK
        integer copy_id FK
        text reservation_date
        text status
    }
    SETTINGS {
        integer id PK
        integer max_loans
        integer loan_days
        real daily_fine
    }
```

ER diyagramında `BOOK_COPIES`, SQLite üzerindeki `BookCopies` tablosunu gösterir. `Settings` tek satırlıdır ve yabancı anahtar bağlantısı yoktur. `Books.category_id` eski şemadan kalan alandır. Kategori arama ve yönetimi `Books.category` üzerinden yürür. Kopya bağlantısı eski ödünç geçmişi kayıtlarında ve henüz eşleşmemiş rezervasyonlarda boş olabilir.

## Sınıf diyagramı

```mermaid
classDiagram
    direction TB
    class User {
        <<abstract>>
        -id
        -username
        -fullName
        -role
        +getRole()
    }
    class BookState {
        <<abstract>>
        +getStatus()*
        +canBorrow()
        +canReturn()
        +canReserve()
    }
    User <|-- Member
    User <|-- Librarian
    UserRepositoryFactory ..> User : olusturur
    BookState <|-- AvailableState
    BookState <|-- LoanedState
    BookState <|-- ReservedState
    BookState <|-- LostState
    BookState <|-- DamagedState
    BookCopy *-- BookState
    CirculationFacade ..> BookCopyRepository
    CirculationFacade ..> BookRepository
    CirculationFacade ..> BookCopy
    LoanRepository ..> BookCopy
    LoanRepository --> LateFeePolicy
```

## Sıralama diyagramı · Personel ödünç verme

```mermaid
sequenceDiagram
    actor P as Personel
    participant C as LoanController
    participant R as LoanRepository
    participant B as BookCopy
    participant D as SQLite
    P->>C: Üye, kitap ve son iade tarihi seçer
    C->>R: save(loan)
    R->>D: İşlemi başlat, ayarları ve aktif ödünçleri oku
    R->>D: Üyeye ayrılan veya raftaki kopyayı bul
    alt Üye, tarih ve kopya uygun
        R->>B: borrow() veya borrowReserved()
        R->>D: Kopyayı güncelle, ödüncü kaydet
        opt Ayrılmış kopya kullanıldı
            R->>D: Rezervasyonu tamamlandı yap
        end
        R->>D: Stok sayısını güncelle, işlemi onayla
        R-->>C: Kaydedilen ödünç
        C-->>P: Başarı bildirimi
    else İş kuralı veya veritabanı hatası
        R->>D: İşlemi geri al
        R-->>C: Başarısızlık
        C-->>P: Uyarı
    end
```

## Tasarım desenleri

| Desen | Uygulandığı yer | Çözdüğü problem |
|---|---|---|
| Singleton | `DatabaseManager.getInstance()` | Şema ve veri geçişlerinin uygulamada tek yönetici üzerinden başlatılması. Veritabanı işlemleri kendi bağlantısını açar. |
| Factory | `UserRepositoryFactory`, `Member`, `Librarian` | Kullanıcı rolüne uygun somut nesnenin oluşturulması tek noktada kalır. |
| Observer | `CirculationFacade.addObserver`, `CirculationView` | Rezervasyon ve kopya işlemleri veritabanında başarıyla tamamlandığında ilgili liste aboneleri yenilenir. |
| State | `BookCopy`, `BookState` ve beş somut durum | Ödünç, iade ve rezervasyon davranışı kopyanın durumuna göre belirlenir. |
| Facade | `CirculationFacade` | Rezervasyon ve kopya işlemlerinde yetki, kopya/stok değişikliği ve işlem sınırı arayüzden tek giriş noktasıyla yönetilir. |
| Strategy | `LateFeePolicy` ve `LoanRepository` | Ceza hesaplama algoritması, ödünç işleminin SQL kodundan ayrılır ve ödünç repository’sine verilir. Günlük hesaplama hem aktif ödünç tahmininde hem iadede kullanılır. |

## Tasarım kararları ve gerekçeleri

| Desen | Bu tercih hangi sorunu önlüyor? |
|---|---|
| Singleton | Her ekran kendi yöneticisini oluştursaydı şema ve parola dönüşümleri gereksiz yere yinelenirdi. Bağlantılar işlem başına açılır. |
| Factory | Rolü somut sınıfa dönüştüren kurallar giriş, kayıt ve profil ekranlarında ayrı ayrı yazılsaydı aynı rol farklı biçimlerde yorumlanabilirdi. |
| Observer | Bir kopya ayrıldığında envanter ve talep listesi birlikte değişir. Bildirim yalnızca işlem onaylandıktan sonra gönderilir. Geri alınan işlem ekrana yansımaz. |
| State | Ödünçteki kopyanın yeniden verilmesini önleyen davranış kopyanın durumuna bağlıdır. Her ekranda ayrı uygunluk kuralları yazmak çelişki yaratırdı. |
| Facade | Rezervasyonu iptal etmek hem talep hem de kopya kaydını etkiler. Tek işlem sınırı, bu iki kayıttan yalnızca birinin güncellenmesini önler. |
| Strategy | Gecikme tarifesi değiştiğinde SQL kodunu değiştirmeye gerek kalmaz. Uygulama günlük tarifeyi kullanır. Alternatif tarife testte gösterilir. |

## Rezervasyon sırasının işleyişi

Bekleyen talep varken personel önce en eski talebe kopya ayırır. Bu aşamada doğrudan raftan ödünç verme durur. Daha önce kopya ayrılan üye kendi kopyasını alabilir. Bekleyen talep kalmadığında serbest kopyalar yeniden doğrudan verilebilir. İptal, ayrılmış kopyayı rafa döndürür. İade, kapanan ödünç kaydına tarihi ve hesaplanan cezayı yazar.

## Geçiş ve veri bütünlüğü

SQLite tetikleyicileri yeni kayıtlarda ve e-posta değişikliklerinde boş olmayan adreslerin tekrarını engeller. Karşılaştırmada SQLite lower ve trim işlevleri kullanılır. Eski mükerrer adresler silinmez. Bunlar düzeltilene kadar kullanıcı adı veya numarası kullanılmalıdır.
