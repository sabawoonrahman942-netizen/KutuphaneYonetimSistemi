# PRJ-1 · Kütüphane Yönetim Sistemi

Kırklareli Üniversitesi Yazılım Mimarisi ve Tasarımı dönem projesi. Üyeler katalogda arama yapar, kendi ödünçlerini, iade geçmişini ve gecikme cezalarını görür, rezervasyon talebi oluşturur. Personel üyeleri, kitapları ve fiziksel kopyaları yönetir, ödünç verir, iade alır ve rezervasyonları kopyalarla eşleştirir.

## Kurulum ve çalıştırma

JDK 23 ve Maven 3.9+ gerekir. JavaFX 22 ve SQLite JDBC bağımlılıklarını Maven indirir. Proje klasöründe çalıştırın:

```powershell
java -version
mvn -version
mvn javafx:run
```

Uygulama, çalışma klasöründe `kutuphane_db.sqlite` dosyasını ve tabloları ilk çalıştırmada oluşturur. İlk yerel yönetici hesabı `admin` / `pass123` ile açılır. Yönetici ilk girişten sonra **Profil** ekranından parolasını değiştirebilir. Yönetici **Kullanıcılar** ekranından personel ve üye hesabı, personel ise üye hesabı oluşturabilir. Kullanıcı adı, kayıtlı e-posta veya üye/kullanıcı numarası ile giriş yapılabilir. Kullanıcı numarası personel ekranındaki **ID** sütununda görünür.

## Roller ve işlemler

| Rol | Yetkiler |
|---|---|
| Üye | Katalogda arama, kendi profilini düzenleme, kendi ödünç, ceza ve iade kayıtlarını görme, rezervasyon oluşturma ve iptal |
| Personel | Üye ve katalog CRUD, üye ödünç detayı, fiziksel envanter yönetimi, ödünç/iade, rezervasyona kopya ayırma, sistem ayarları |
| Yönetici | Personel yetkileri ve personel hesaplarının yönetimi |

**Envanter ve Ayarlar** ekranında fiziksel kopyalar, rezervasyon sırası ve ödünç kuralları yönetilir. İade sırasında gecikme gün sayısı sistem tarihinden hesaplanır, günlük ceza ile çarpılır ve tutar ödünç kaydına yazılır. Rezervasyona ayrılmış kopya yalnızca talebin sahibi için ödünce açılır. İptalde ayrılan kopya rafa döner. İşlem geçmişi olan kitap veya kullanıcı silinemez.

## Mimari ve diyagramlar

JavaFX kontrolcüleri ve görünümleri kullanıcı etkileşimini yönetir. Repository sınıfları SQLite erişimini yürütür. Model sınıfları kullanıcıları, kitapları, kopyaları ve kopya durumlarını temsil eder. [Use Case, ER, sınıf ve sıralama diyagramları ile desen açıklamaları](MIMARI.md).

## Ekip

- [Fazl Rahman Sabawoon](https://github.com/sabawoonrahman942-netizen)

Diğer ekip üyesinin adı ve GitHub profili eklenecek.

[Özel GitHub deposu](https://github.com/sabawoonrahman942-netizen/KutuphaneYonetimSistemi)
