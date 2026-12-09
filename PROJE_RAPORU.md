# Kocaeli Üniversitesi Teknoloji Fakültesi Bilişim Sistemleri Mühendisliği
## 2026-2027 Güz Dönemi TBL223: Mobil Uygulama Geliştirme Dersi
# Proje Raporu: Kitap Dünyası (Online Kitaplık ve E-Ticaret Mobil Uygulaması)

**Öğrenci Adı Soyadı:** Veli Emir Sönmez  
**Öğrenci No:** 251307087  
**E-posta:** 251307087@kocaeli.edu.tr  
**Bölüm:** Bilişim Sistemleri Mühendisliği  
**Ders:** TBL223 - Mobil Uygulama Geliştirme  
**Geliştirme Ortamı:** Android Studio (Empty Views Activity), Kotlin, XML Layouts, ViewBinding, Material Components 3, Coil  
**Veritabanı:** Google Firebase Cloud Firestore (NoSQL Document Store, Proje ID: `kitapproje-167f4`) & Firebase Authentication  
**Firebase Konsol Erişimi:** https://console.firebase.google.com/project/kitapproje-167f4/firestore  

---

## 1. Özet (Abstract)
Bu proje kapsamında; Android Studio'nun **Empty Views Activity** mimarisi, Kotlin programlama dili, XML ekran tasarımları (`res/layout/`), **ViewBinding** ve **Material Components 3** bileşenleri kullanılarak rol tabanlı erişim kontrolüne (RBAC) sahip **Kitap Dünyası** mobil uygulaması geliştirilmiştir. Uygulama, Google Firebase Cloud Firestore NoSQL veritabanı (`kitapproje-167f4`) ile çift yönlü senkronize çalışmakta, iki farklı harici Web REST API'sini (Google Books / OpenLibrary ve ExchangeRate-API) ve cihazın donanımsal ivmeölçer (`TYPE_ACCELEROMETER`) sensörünü kullanmaktadır. Ağ kesintisi veya yüksek gecikme durumlarına karşı 2,5 saniyelik bulut zaman aşımı koruması (`bulutDeneme`) ve çevrimdışı öncelikli (offline-first) yerel yedekleme mekanizması ile kesintisiz çalışma sağlanmıştır.

---

## 2. Giriş (Introduction)
Mobil cihazların gündelik hayattaki yeri büyüdükçe kitap keşfi, kütüphane takibi ve çevrimiçi kitap alışverişi de mobil platformlara taşınmıştır. TBL223 Mobil Uygulama Geliştirme dersi kapsamında hazırlanan bu projenin amacı; Android'in klasik ve endüstride yaygın **Empty Views Activity** (XML + `AppCompatActivity` + `Fragment` + `RecyclerView` + `ViewBinding`) yapısını kullanarak kullanıcı yönetimi, NoSQL veritabanı tasarımı, harici REST API tüketimi ve donanım sensörü entegrasyonunu uçtan uca gerçeklemektir.

Proje isterleri doğrultusunda **Yönetici (Admin)** ve **Standart Kullanıcı (User)** olmak üzere iki ayrı rol kurgulanmış; ürün CRUD işlemleri, fotoğraf ekleme/düzenleme, kullanıcı dondurma/silme, sepet ve GPS destekli sipariş tamamlama, canlı döviz kurları, harici kitap arama ve sallayarak kitap önerisi alma özellikleri toplam **11 ayrı XML ekranı** üzerinde hayata geçirilmiştir.

---

## 3. Sistem Mimarisi ve Yöntem (Methodology)

### 3.1. Empty Views Activity Mimarisi ve Merkezi Durum Yönetimi
Uygulama, sunum ve savunma sırasında kolayca okunup anlatılabilen yalın bir dosya düzeniyle yapılandırılmıştır:
- **Arayüz Katmanı (`Activity` & `Fragment` + XML + ViewBinding):** Tüm ekranlar `res/layout/` altında XML dosyaları olarak tasarlanmış ve Kotlin tarafında `ViewBinding` ile tip güvenli (type-safe) biçimde bağlanmıştır. Listeler `RecyclerView` ve özel satır tasarımlarıyla (`item_kitap.xml`, `item_sepet.xml`, `item_siparis.xml`, `item_google_kitap.xml`, `item_admin_*.xml`), alt gezinme `BottomNavigationView`, yönetici alt görünümleri ise `TabLayout` ile yönetilir. Görseller `Coil` kütüphanesiyle asenkron yüklenir.
- **Merkezi Durum (`data/AppState.kt`):** Aktif oturum kullanıcısı, alışveriş sepeti ve canlı döviz kurları tek merkezde tutularak `Activity` ve `Fragment` bileşenleri arasında tutarlı veri akışı sağlanır.
- **Veri ve Bulut Katmanı (`data/FirebaseRepository.kt`):** Firebase Authentication ve Cloud Firestore işlemleri tek bir `object FirebaseRepository` altında toplanmıştır. Her bulut çağrısı `bulutDeneme` (2,5 saniye `withTimeoutOrNull`) korumasından geçer; internet yavaşsa veya kapalıysa uygulama donmadan yerel tohum verisi (offline-first fallback) üzerinden çalışmaya devam eder.
- **Web API ve Donanım Katmanı (`data/ApiServices.kt`, `sensor/ShakeDetector.kt`, `model/Models.kt`):** REST API çağrıları `Dispatchers.IO` üzerinde asenkron çalışır; ivmeölçer dinleyicisi `MainActivity` yaşam döngüsüne (`onResume`/`onPause`) bağlıdır.

### 3.2. Rol Tabanlı Erişim Kontrolü (RBAC)
Uygulama iki temel kullanıcı rolü üzerine kurulmuştur:
1. **Yönetici (Admin):** `MainActivity` üst araç çubuğunda yalnızca `role == "admin"` hesaplara görünen Yönetim Paneli düğmesi üzerinden 4 sekmeli `AdminFragment` ekranına erişir. Kitap ekleme/güncelleme/silme, kapak fotoğrafı ekleme/düzenleme/temizleme, satışa açma/kapatma (`satistaMi`), tüm kullanıcıları listeleme/düzenleme/dondurma/aktif etme/silme, gelen siparişleri inceleyip onaylama ve tohum veri / canlı JSON yedeği alma yetkilerine sahiptir.
2. **Kullanıcı (User):** Kayıt olma, giriş yapma, şifre sıfırlama, profilinde ad-soyad ve e-posta güncelleme, hesabını pasifleştirme (dondurma), kitapları arama ve kategoriye göre filtreleme, detay ekranında canlı döviz karşılıklarını görme, sepete ekleyip çıkarma, GPS destekli adres doldurma ile sipariş verme ve geçmiş sipariş durumunu takip etme yetkilerine sahiptir.

```mermaid
graph TD
    User([Kullanıcı / Ziyaretçi]) --> Login[LoginActivity / RegisterActivity / ResetPasswordActivity]
    Login --> Main[MainActivity: Toolbar + BottomNavigationView + ShakeDetector]
    Main --> RoleCheck{Rol Kontrolü}

    RoleCheck -->|Admin| AdminPanel[AdminFragment - 4 Sekme]
    RoleCheck -->|User & Admin| UserTabs[Katalog / Keşfet / Sepet / Siparişler / Profil]

    subgraph AdminYetkileri [Yönetici Yetkileri]
        AdminPanel --> AdminBooks[Kitaplar: CRUD + Fotoğraf + Satış Toggle]
        AdminPanel --> AdminUsers[Kullanıcılar: Listele / Düzenle / Dondur / Sil]
        AdminPanel --> AdminOrders[Siparişler: İncele & Onayla]
        AdminPanel --> AdminBackup[Yedek & Tohum: 12 Kitap / 10 Kullanıcı / JSON Yedek]
    end

    subgraph UserYetkileri [Kullanıcı Yetkileri]
        UserTabs --> Catalog[CatalogFragment & BookDetailActivity]
        UserTabs --> Explore[ExploreFragment: Google Books & OpenLibrary API]
        UserTabs --> Cart[CartFragment: ExchangeRate-API & GPS Adres]
        UserTabs --> Orders[OrdersFragment: Sipariş Takibi]
        UserTabs --> Profile[ProfileFragment: Güncelle / Şifre / Hesap Dondur]
    end
```

---

### 3.3. NoSQL Veritabanı Tasarımı ve Erişim Kılavuzu (Cloud Firestore)
Uygulamada belge tabanlı NoSQL veritabanı olan **Google Cloud Firestore** kullanılmıştır.
- **Proje ID:** `kitapproje-167f4`
- **Firestore Konsol Adresi:** https://console.firebase.google.com/project/kitapproje-167f4/firestore
- **Koleksiyonlar ve Kayıt Sayıları:**
  - `books`: **12 kayıt** (klasik, roman, bilim kurgu vb. örnek kitap envanteri)
  - `users`: **10 kayıt** (yönetici ve standart kullanıcı profilleri)
  - `orders`: **2+ kayıt** (örnek ve canlı oluşturulan siparişler)
- **NoSQL Yedek Dosyası:** Depo kök dizinindeki `firebase_database_backup.json` dosyası tüm koleksiyonların güncel JSON çıktısını içerir; ayrıca Admin panelindeki *Yedek & Tohum* sekmesinden canlı JSON yedeği üretilebilir.

```mermaid
erDiagram
    USERS {
        string uid PK "Firebase Auth / Yerel UID"
        string adSoyad "Ad ve Soyad"
        string eposta "E-posta Adresi"
        string role "admin veya user"
        boolean aktifMi "Hesap Aktiflik / Dondurma Durumu"
        long kayitTarihi "Kayıt Zaman Damgası (ms)"
    }

    BOOKS {
        string id PK "Kitap Doküman Kimliği"
        string baslik "Kitap Başlığı"
        string yazar "Yazar Adı"
        double fiyat "Birim Satış Fiyatı (TL)"
        int stok "Stok Adedi"
        string saticiAdi "Satıcı Sahaf / Mağaza"
        string kategori "Klasik, Roman, Bilim Kurgu vb."
        string kapakUrl "Kapak Görseli URL"
        boolean satistaMi "Satışta Olma Durumu"
        string isbn "Uluslararası Standart Kitap Numarası"
        int sayfaSayisi "Sayfa Sayısı"
    }

    ORDERS {
        string id PK "Sipariş Doküman Kimliği"
        string kullaniciId FK "Siparişi Veren Kullanıcı UID"
        string aliciAdi "Alıcı Adı Soyadı"
        string aliciEposta "Alıcı E-posta"
        string teslimatAdresi "GPS / Metin Teslimat Adresi"
        double toplamTutar "Sipariş Toplam Tutarı (TL)"
        string durum "Bekliyor veya Onaylandı"
        long olusturmaTarihi "Sipariş Zaman Damgası (ms)"
    }

    USERS ||--o{ ORDERS : "sipariş verir"
    ORDERS ||--|{ BOOKS : "içerir (SiparisKalemi)"
```

---

### 3.4. Harici Web REST API Entegrasyonları
Projede iki farklı harici Web REST API'si Kotlin Coroutines (`Dispatchers.IO`) ile entegre edilmiştir:

1. **Web API 1: Google Books & OpenLibrary REST API**
   - **Kullanıldığı Ekran:** `ui/ExploreFragment.kt` (`fragment_explore.xml`)
   - **İşlev:** Kullanıcının girdiği kitap veya yazar adına göre canlı arama yapılır; kapak görseli, yazar, sayfa sayısı ve ISBN bilgileri getirilir. Google Books API kota sınırına (HTTP 429) takıldığında sistem otomatik olarak OpenLibrary API'sine geçerek aramayı kesintisiz sürdürür.
   - **Admin Özelliği:** Yönetici bulunan bir kitabı tek dokunuşla mağaza kataloğuna aktarabilir.

2. **Web API 2: ExchangeRate-API (Canlı Döviz Kuru API)**
   - **Kullanıldığı Ekranlar:** `BookDetailActivity.kt`, `ui/CartFragment.kt` ve `ui/CatalogFragment.kt`
   - **İşlev:** `https://open.er-api.com/v6/latest/TRY` uç noktasına HTTP GET isteği yapılarak Türk Lirası bazlı güncel USD ($) ve EUR (€) kurları alınır; kitap fiyatları ve sepet toplamı canlı döviz karşılıklarıyla birlikte gösterilir.

---

### 3.5. Donanımsal Sensör Entegrasyonu (İvmeölçer / Accelerometer)
- **Kullanılan Donanım:** Android `Sensor.TYPE_ACCELEROMETER` ve `Vibrator` (`sensor/ShakeDetector.kt`, `MainActivity.kt`)
- **İşlev:** Kullanıcı cihazı fiziksel olarak salladığında `ShakeDetector` yerçekimi ivmesinden arındırılmış net ivme büyüklüğünü ($a_{\text{net}} = \sqrt{a_x^2 + a_y^2 + a_z^2} - g$) hesaplar. Eşik değeri ($13.5\,\text{m/s}^2$) aşıldığında cihaz titreşim verir ve katalogdaki kitaplardan rastgele bir "Şanslı Kitap Önerisi" diyaloğu açılır.

---

## 4. Ekran Tasarımları ve Fonksiyonel Karşılıkları

İsterlerde en az yedi (7) ekran talep edilmiş olup, uygulamada **11 ayrı XML ekranı** (Admin panelinde 4 alt sekme dahil) geliştirilmiştir:

| No | Ekran Adı | Kotlin Sınıfı | XML Yerleşim Dosyası | İster Karşılığı |
|---|---|---|---|---|
| 1 | Giriş Ekranı | `LoginActivity.kt` | `activity_login.xml` | [İSTER 2.1] Kullanıcı Girişi, Demo Giriş & Pasif Hesap Engeli |
| 2 | Kayıt Ekranı | `RegisterActivity.kt` | `activity_register.xml` | [İSTER 2.1 & 2.2] Yeni Üye Kaydı & Admin/User Rol Seçimi |
| 3 | Şifre Sıfırlama | `ResetPasswordActivity.kt` | `activity_reset_password.xml` | [İSTER 2.1] E-posta ile Şifre Sıfırlama Talebi |
| 4 | Ana Kabuk Ekranı | `MainActivity.kt` | `activity_main.xml` | Toolbar, Rol Kontrollü Admin Düğmesi, BottomNav & ShakeDetector |
| 5 | Kitap Kataloğu | `ui/CatalogFragment.kt` | `fragment_catalog.xml` | [İSTER 2.2.2] Ürün Listeleme (`RecyclerView`), Arama & Kategori Filtresi |
| 6 | Kitap Detay | `BookDetailActivity.kt` | `activity_book_detail.xml` | [İSTER 2.2.2 & 2.3] Detay Görünümü, Canlı Döviz Kuru & Sepete Ekle |
| 7 | Kitap Keşif (API) | `ui/ExploreFragment.kt` | `fragment_explore.xml` | [İSTER 2.3] Google Books & OpenLibrary Web API Araması |
| 8 | Alışveriş Sepeti | `ui/CartFragment.kt` | `fragment_cart.xml` | [İSTER 2.2.2 & 2.3] Sepet Yönetimi, Döviz Toplamı & GPS Adres Doldurma |
| 9 | Siparişlerim | `ui/OrdersFragment.kt` | `fragment_orders.xml` | [İSTER 2.2.2] Geçmiş Siparişler ve Canlı Onay Durumu |
| 10 | Kullanıcı Profili | `ui/ProfileFragment.kt` | `fragment_profile.xml` | [İSTER 2.1] Ad-Soyad/E-posta Güncelle, Şifre Sıfırla, Hesap Dondur, Çıkış |
| 11 | Yönetici Paneli (4 Sekme) | `ui/AdminFragment.kt` | `fragment_admin.xml` | [İSTER 2.2.1 & 2.3] Kitaplar (CRUD+Foto), Kullanıcılar, Siparişler, Yedek & Tohum |

---

## 5. Sunum ve Savunma Kılavuzu (Hangi İster Kodda Nerede?)

Jüri sunumu ve kod savunması sırasında doğrudan açılabilecek dosya ve fonksiyon referansları aşağıdadır:

### [İSTER 2.1] Temel Kullanıcı Yönetimi
- **Kullanıcı Kaydı:** `data/FirebaseRepository.kt` -> `kayitOl()` (satır 281), `RegisterActivity.kt` (`activity_register.xml`)
- **Kullanıcı Girişi & Pasif Hesap Engeli:** `data/FirebaseRepository.kt` -> `girisYap()` (satır 312), `LoginActivity.kt` (`activity_login.xml`)
- **Ad-Soyad Güncelleme:** `data/FirebaseRepository.kt` -> `adSoyadGuncelle()` (satır 379), `ui/ProfileFragment.kt`
- **E-posta Güncelleme:** `data/FirebaseRepository.kt` -> `epostaGuncelle()` (satır 390), `ui/ProfileFragment.kt`
- **Şifre Sıfırlama:** `data/FirebaseRepository.kt` -> `sifreSifirla()` (satır 374), `ResetPasswordActivity.kt` & `ui/ProfileFragment.kt`
- **Hesabı Pasifleştirme (Dondurma):** `data/FirebaseRepository.kt` -> `hesabiPasiflestir()` (satır 403), `ui/ProfileFragment.kt`

### [İSTER 2.2.1] Admin Yetkileri
- **Kitap CRUD & Fotoğraf / Satış Durumu:** `data/FirebaseRepository.kt` -> `kitapEkle()` (satır 474), `kitapGuncelle()` (satır 485), `kitapSil()` (satır 495), `kitapSatisDurumuDegistir()` (satır 502) ve `ui/AdminFragment.kt` (`dialog_kitap_form.xml`)
- **Kullanıcı Listeleme, Düzenleme, Dondurma ve Silme:** `data/FirebaseRepository.kt` -> `kullanicilariCanliDinle()` (satır 516), `kullaniciDurumToggle()` (satır 551), `kullaniciGuncelle()` (satır 561), `kullaniciSil()` (satır 571) ve `ui/AdminFragment.kt` (`dialog_kullanici_form.xml`)
- **Sipariş Listeleme ve Onaylama:** `data/FirebaseRepository.kt` -> `tumSiparisleriCanliDinle()` (satır 648), `siparisDurumGuncelle()` (satır 713) ve `ui/AdminFragment.kt`

### [İSTER 2.2.2] User Yetkileri
- **Katalog ve Detay:** `ui/CatalogFragment.kt` (`fragment_catalog.xml`) ve `BookDetailActivity.kt` (`activity_book_detail.xml`)
- **Sepet ve Merkezi Durum:** `ui/CartFragment.kt` (`fragment_cart.xml`) ve `data/AppState.kt` (`sepeteEkle()`, `sepetToplamTutar()`)
- **Sipariş Verme ve Otomatik Stok Düşme:** `data/FirebaseRepository.kt` -> `siparisVer()` (satır 582)
- **Sipariş Geçmişi:** `ui/OrdersFragment.kt` (`fragment_orders.xml`) ve `kullaniciSiparisleriniCanliDinle()` (satır 698)

### [İSTER 2.3] Teknik Gereksinimler
- **2,5 sn Bulut Zaman Aşımı Koruması:** `data/FirebaseRepository.kt` -> `bulutDeneme()` (satır 36)
- **Web API 1 (Google Books & OpenLibrary):** `data/ApiServices.kt` -> `googleKitapAra()` (satır 27), `ui/ExploreFragment.kt`
- **Web API 2 (ExchangeRate-API):** `data/ApiServices.kt` -> `guncelKurlariGetir()` (satır 144)
- **Donanım Sensörü (İvmeölçer):** `sensor/ShakeDetector.kt` -> `ShakeDetector`, `MainActivity.kt`
- **Tohum Veri & JSON Yedek:** `data/FirebaseRepository.kt` -> `ornekVerileriYukle()` (satır 727), `veritabaniYedegiJsonUret()` (satır 748) ve kök dizindeki `firebase_database_backup.json`

---

## 6. Deneysel Sonuçlar ve Doğrulama
Uygulama, Android Emulator (Pixel 5) üzerinde tüm ekranlarıyla çalıştırılarak doğrulanmış ve güncel ekran görüntüleri `docs/screenshots/` klasörüne kaydedilmiştir:
- **Kimlik Doğrulama (`screen_auth.png`):** Giriş, kayıt, şifre sıfırlama ve pasif hesap engelleme akışları doğrulandı.
- **Katalog, Detay ve Keşif (`screen_catalog.png`, `screen_detail.png`, `screen_kesif_loaded.png`):** XML + `RecyclerView` listeleme, kategori filtreleme, Coil kapak yükleme, canlı döviz kuru dönüşümü ve Google Books / OpenLibrary araması test edildi.
- **Sepet, Sipariş ve Profil (`screen_cart.png`, `screen_order_done.png`, `screen_orders.png`, `screen_profile.png`):** GPS ile adres doldurma, sipariş oluşturma sonrası stok düşüşü, sipariş durumu takibi ve profil güncelleme/dondurma işlemleri doğrulandı.
- **Yönetici Paneli (`screen_admin_books.png`, `screen_admin_users.png`, `screen_admin_orders.png`, `screen_admin_backup.png`):** 4 sekmenin tamamında kitap CRUD + fotoğraf yönetimi, kullanıcı dondurma/silme, sipariş onaylama ve canlı JSON yedekleme sorunsuz çalıştı.

---

## 7. Sonuç
Bu çalışma ile TBL223 Mobil Uygulama Geliştirme dersi kapsamındaki tüm işlevsel ve teknik isterler Android Studio Empty Views Activity (XML + ViewBinding + Material Components 3) mimarisiyle eksiksiz biçimde tamamlanmıştır.

---

## 8. Kaynakça
1. Android Developers, *View Binding & Layouts in XML*, https://developer.android.com/topic/libraries/view-binding
2. Material Design, *Material Components for Android (MDC-Android 3)*, https://github.com/material-components/material-components-android
3. Firebase Documentation, *Cloud Firestore for Android*, https://firebase.google.com/docs/firestore
4. Open Library Developer Portal, *Search API & Covers API*, https://openlibrary.org/dev/docs/api/search
5. ExchangeRate-API, *Open Access Foreign Exchange Rates API*, https://open.er-api.com/
6. Android Developers, *Motion Sensors & Accelerometer*, https://developer.android.com/develop/sensors-and-location/sensors/sensors_motion
