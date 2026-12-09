# PRJ-1 Mimari ve Tasarım

## Kullanım senaryoları

```mermaid
flowchart TB
    U["Üye"]
    P["Personel"]
    A["Yönetici"]
    subgraph S["Kütüphane Yönetim Sistemi"]
        G(["Giriş ve kendi profilini düzenleme"])
        K(["Katalog ve kendi ödünç geçmişi"])
        R(["Rezervasyon oluşturma ve iptal"])
        M(["Kitap, kopya ve üye yönetimi"])
        O(["Ödünç verme, iade ve ceza takibi"])
        T(["Rezervasyonu kopyaya bağlama"])
        Y(["Ödünç ve ceza ayarlarını düzenleme"])
        H(["Personel hesabı yönetme"])
    end
    U --- G & K & R
    P --- G & M & O & T & Y
    A --- H
    A -->|Personel yetkilerini de kullanır| P
```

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
