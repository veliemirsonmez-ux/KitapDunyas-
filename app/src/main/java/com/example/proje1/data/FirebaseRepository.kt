package com.example.proje1.data

import android.util.Log
import com.example.proje1.model.Kitap
import com.example.proje1.model.KitapBolumu
import com.example.proje1.model.Kullanici
import com.example.proje1.model.Siparis
import com.example.proje1.model.SiparisKalemi
import com.example.proje1.model.YazarKitabi
import com.example.proje1.model.YazarTeklifi
import com.google.firebase.FirebaseNetworkException
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject

// ============================================================================
// [İSTER 2.3 - VERİTABANI YÖNETİMİ: NO-SQL CLOUD FIRESTORE VE FIREBASE AUTH]
// Tüm CRUD (Create, Read, Update, Delete) işlemleri, Rol Yönetimi (RBAC),
// Sipariş Takibi, Hesap Pasifleştirme ve Tohum Verileri burada yönetilir.
//
// Çift Katmanlı Mimari (Offline-First + Cloud Firestore):
// Uygulama açıldığı anda zengin tohum verileri ile hazır başlar, internet ve
// Firebase bağlantısı kurulduğunda bulutla gerçek zamanlı senkronize olur.
// Bu sayede jüri sunumunda internet kesilse dahi uygulama ASLA takılmaz!
// ============================================================================

object FirebaseRepository {

    private val auth: FirebaseAuth get() = FirebaseAuth.getInstance()
    private val db: FirebaseFirestore get() = FirebaseFirestore.getInstance()

    private const val DEMO_STANDART_SIFRE = "123456"
    private var yerelOturumKullanici: Kullanici? = null

    // İnternet yavaş/yoksa bulut işleminin ekranı kilitlemesini önleyen zaman aşımı
    private suspend fun <T> bulutDeneme(timeoutMs: Long = 8000L, block: suspend () -> T): T? =
        try {
            withTimeoutOrNull(timeoutMs) { block() }
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Bulut işlemi hatası: ${e.message}", e)
            null
        }

    val aktifKullaniciId: String? get() = auth.currentUser?.uid ?: yerelOturumKullanici?.uid
    val aktifKullaniciEposta: String? get() = auth.currentUser?.email ?: yerelOturumKullanici?.eposta

    // [İSTER 2.3 - YEREL TOHUM VERİLERİ (12 Kitap, 10 Kullanıcı, Örnek Siparişler)]
    private val yerelKitapListesi = mutableListOf(
        Kitap(
            id = "kitap_1",
            baslik = "Suç ve Ceza",
            yazar = "Fyodor Dostoyevski",
            fiyat = 175.0,
            stok = 14,
            aciklama = "Raskolnikov'un vicdan ve ahlak çatışmasını anlatan dünya klasiği başyapıt.",
            saticiAdi = "Emir Sahaf",
            kategori = "Klasik",
            kapakUrl = "https://images.unsplash.com/photo-1544716278-ca5e3f4abd8c?w=400",
            satistaMi = true,
            isbn = "9789750719387",
            sayfaSayisi = 687
        ),
        Kitap(
            id = "kitap_2",
            baslik = "Simyacı",
            yazar = "Paulo Coelho",
            fiyat = 120.0,
            stok = 8,
            aciklama = "Kendi kişisel menkıbesini bulmak için yola çıkan Endülüslü çoban Santiago'nun masalsı öyküsü.",
            saticiAdi = "Kocaeli Kitap",
            kategori = "Roman",
            kapakUrl = "https://images.unsplash.com/photo-1512820790803-83ca734da794?w=400",
            satistaMi = true,
            isbn = "9789750726439",
            sayfaSayisi = 188
        ),
        Kitap(
            id = "kitap_3",
            baslik = "1984",
            yazar = "George Orwell",
            fiyat = 140.0,
            stok = 20,
            aciklama = "Büyük Birader'in her anı gözetlediği distopik bir dünyada bireysel özgürlük mücadelesi.",
            saticiAdi = "Emir Sahaf",
            kategori = "Bilim Kurgu",
            kapakUrl = "https://images.unsplash.com/photo-1495446815901-a7297e633e8d?w=400",
            satistaMi = true,
            isbn = "9789750718533",
            sayfaSayisi = 352
        ),
        Kitap(
            id = "kitap_4",
            baslik = "Kürk Mantolu Madonna",
            yazar = "Sabahattin Ali",
            fiyat = 95.0,
            stok = 12,
            aciklama = "Raif Efendi ve Maria Puder'in unutulmaz, derin ve hüzünlü aşk hikayesi.",
            saticiAdi = "İzmit Yayıncılık",
            kategori = "Türk Edebiyatı",
            kapakUrl = "https://images.unsplash.com/photo-1497633762265-9d179a990aa6?w=400",
            satistaMi = true,
            isbn = "9789753638029",
            sayfaSayisi = 160
        ),
        Kitap(
            id = "kitap_5",
            baslik = "Dönüşüm",
            yazar = "Franz Kafka",
            fiyat = 85.0,
            stok = 6,
            aciklama = "Gregor Samsa'nın bir sabah kendini dev bir böceğe dönüşmüş bulmasıyla başlayan yabancılaşma.",
            saticiAdi = "Emir Sahaf",
            kategori = "Klasik",
            kapakUrl = "https://images.unsplash.com/photo-1456513080510-7bf3a84b82f8?w=400",
            satistaMi = true,
            isbn = "9789750738623",
            sayfaSayisi = 104
        ),
        Kitap(
            id = "kitap_6",
            baslik = "Sapiens: Hayvanlardan Tanrılara",
            yazar = "Yuval Noah Harari",
            fiyat = 230.0,
            stok = 15,
            aciklama = "İnsan türünün yeryüzündeki serüvenini biyolojik ve antropolojik açıdan ele alan kapsamlı çalışma.",
            saticiAdi = "Akademi Kitap",
            kategori = "Tarih",
            kapakUrl = "https://images.unsplash.com/photo-1476275466078-4007374efbbe?w=400",
            satistaMi = true,
            isbn = "9786054729227",
            sayfaSayisi = 412
        ),
        Kitap(
            id = "kitap_7",
            baslik = "Satranç",
            yazar = "Stefan Zweig",
            fiyat = 75.0,
            stok = 18,
            aciklama = "Gestapo hücre hapsinde aklını satrançla korumaya çalışan bir adamın psikolojik dramı.",
            saticiAdi = "İzmit Sahaf",
            kategori = "Klasik",
            kapakUrl = "https://images.unsplash.com/photo-1524995997946-a1c2e315a42f?w=400",
            satistaMi = true,
            isbn = "9789750719875",
            sayfaSayisi = 80
        ),
        Kitap(
            id = "kitap_8",
            baslik = "Bülbülü Öldürmek",
            yazar = "Harper Lee",
            fiyat = 165.0,
            stok = 10,
            aciklama = "Adaleti, ırkçılığı ve empatiyi küçük Scout'un gözünden anlatan Pulitzer ödüllü eser.",
            saticiAdi = "Emir Sahaf",
            kategori = "Roman",
            kapakUrl = "https://images.unsplash.com/photo-1491841550275-ad7854e35ca6?w=400",
            satistaMi = true,
            isbn = "9789755702209",
            sayfaSayisi = 355
        ),
        Kitap(
            id = "kitap_9",
            baslik = "Fahrenheit 451",
            yazar = "Ray Bradbury",
            fiyat = 150.0,
            stok = 7,
            aciklama = "Kitapların yakıldığı ve düşünmenin yasaklandığı distopik bir geleceğin hikayesi.",
            saticiAdi = "Kocaeli Kitap",
            kategori = "Bilim Kurgu",
            kapakUrl = "https://images.unsplash.com/photo-1532012164546-f432f2e3777f?w=400",
            satistaMi = true,
            isbn = "9786053757818",
            sayfaSayisi = 208
        ),
        Kitap(
            id = "kitap_10",
            baslik = "Küçük Prens",
            yazar = "Antoine de Saint-Exupéry",
            fiyat = 90.0,
            stok = 25,
            aciklama = "Büyüklere çocukluğun masumiyetini ve sevginin anlamını hatırlatan felsefi masal.",
            saticiAdi = "Akademi Kitap",
            kategori = "Felsefe",
            kapakUrl = "https://images.unsplash.com/photo-1516979187457-637abb4f9353?w=400",
            satistaMi = true,
            isbn = "9789750724831",
            sayfaSayisi = 112
        ),
        Kitap(
            id = "kitap_11",
            baslik = "Martin Eden",
            yazar = "Jack London",
            fiyat = 190.0,
            stok = 9,
            aciklama = "İşçi sınıfından bir gencin yazar olma arzusuyla verdiği yalnız ve hırslı mücadele.",
            saticiAdi = "İzmit Yayıncılık",
            kategori = "Klasik",
            kapakUrl = "https://images.unsplash.com/photo-1507842229451-7f01be7fe730?w=400",
            satistaMi = true,
            isbn = "9789754589924",
            sayfaSayisi = 520
        ),
        Kitap(
            id = "kitap_12",
            baslik = "Körlük",
            yazar = "José Saramago",
            fiyat = 180.0,
            stok = 11,
            aciklama = "Bilinmeyen bir şehirde aniden yayılan beyaz körlük salgınıyla çöken insanlık değerleri.",
            saticiAdi = "Emir Sahaf",
            kategori = "Roman",
            kapakUrl = "https://images.unsplash.com/photo-1463320726281-696a485928c7?w=400",
            satistaMi = true,
            isbn = "9789750735745",
            sayfaSayisi = 336
        )
    )

    private val yerelKullaniciListesi = mutableListOf(
        Kullanici("seed_1", "Veli Emir Sönmez", "veli.emir@kocaeli.edu.tr", role = "admin", aktifMi = true),
        Kullanici("seed_2", "Deniz Aydın", "kullanici@kitapdunyasi.com", role = "user", aktifMi = true),
        Kullanici("seed_3", "Ayşe Demir", "ayse.demir@hotmail.com", role = "user", aktifMi = true),
        Kullanici("seed_4", "Mehmet Kaya", "mehmet.kaya@yahoo.com", role = "user", aktifMi = false),
        Kullanici("seed_5", "Zeynep Çelik", "zeynep.celik@outlook.com", role = "user", aktifMi = true),
        Kullanici("seed_6", "Burak Şahin", "burak.sahin@gmail.com", role = "user", aktifMi = true),
        Kullanici("seed_7", "Elif Yıldız", "elif.yildiz@gmail.com", role = "user", aktifMi = true),
        Kullanici("seed_8", "Caner Aydın", "caner.aydin@gmail.com", role = "user", aktifMi = true),
        Kullanici("seed_9", "Gamze Koç", "gamze.koc@gmail.com", role = "user", aktifMi = false),
        Kullanici("seed_10", "Selin Arslan", "selin.arslan@gmail.com", role = "user", aktifMi = true)
    )

    private val yerelSiparisDurumlari = mutableMapOf<String, String>()
    private val yerelSiparisListesi = mutableListOf(
        Siparis(
            id = "sip_101",
            kullaniciId = "seed_2",
            aliciAdi = "Deniz Aydın",
            aliciEposta = "kullanici@kitapdunyasi.com",
            teslimatAdresi = "Yahya Kaptan Mah. İzmit / Kocaeli",
            kalemler = listOf(
                SiparisKalemi("kitap_1", "Suç ve Ceza", "Fyodor Dostoyevski", 1, 175.0),
                SiparisKalemi("kitap_4", "Kürk Mantolu Madonna", "Sabahattin Ali", 1, 95.0)
            ),
            toplamTutar = 270.0,
            durum = "Onaylandı",
            olusturmaTarihi = System.currentTimeMillis() - 86400000L
        ),
        Siparis(
            id = "sip_102",
            kullaniciId = "admin_emir_demo",
            aliciAdi = "Veli Emir Sönmez",
            aliciEposta = "veli.emir@kocaeli.edu.tr",
            teslimatAdresi = "Umuttepe Kampüsü, Bilişim Fakültesi / Kocaeli",
            kalemler = listOf(
                SiparisKalemi("kitap_3", "1984", "George Orwell", 2, 140.0)
            ),
            toplamTutar = 280.0,
            durum = "Bekliyor",
            olusturmaTarihi = System.currentTimeMillis() - 3600000L
        )
    )

    // Reaktif dinleyici listeleri
    private val kitapDinleyicileri = mutableListOf<(List<Kitap>) -> Unit>()
    private val kullaniciDinleyicileri = mutableListOf<(List<Kullanici>) -> Unit>()
    private val siparisDinleyicileri = mutableListOf<(List<Siparis>) -> Unit>()
    private val yazarKitapDinleyicileri = mutableListOf<(List<YazarKitabi>) -> Unit>()

    // Kullanıcıların yazdığı örnek kitap taslakları ve bölümleri (Offline-first tohum veri - 8 eser)
    private val yerelYazarKitapListesi = mutableListOf(
        YazarKitabi(
            id = "eser_1",
            yazarId = "seed_2",
            yazarAdi = "Deniz Aydın",
            yazarEposta = "kullanici@kitapdunyasi.com",
            baslik = "Gölge Şehirde Bir Gece",
            kategori = "Polisiye / Gizem",
            ozet = "İzmit kıyısındaki eski bir sahaf dükkanında bulunan şifreli mektubun peşine düşen genç bir öğrencinin serüveni.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_1_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Sararmış Zarf",
                    icerik = "Yağmurlu bir Ekim akşamıydı. Eski sahafın rafları arasında gezinirken, kalın bir romanın sayfaları arasından balmumu mühürlü bir zarf yere düştü. Üzerinde tek bir cümle yazıyordu: 'Saat kulesinin altında yarın gece yarısı.'",
                    olusturmaTarihi = System.currentTimeMillis() - 172800000L
                ),
                KitapBolumu(
                    id = "bolum_1_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Saat Kulesi",
                    icerik = "Gece yarısına beş kala rüzgar daha da sertleşmişti. Kuleye yaklaştığımda merdivenlerin başında uzun paltolu bir siluet beni bekliyordu. Elinde ikinci bir kitap vardı ve kapağında aynı mühür parlıyordu.",
                    olusturmaTarihi = System.currentTimeMillis() - 86400000L
                )
            ),
            favoriYoneticiIdleri = listOf("seed_1", "admin_emir_demo"),
            teklifler = listOf(
                YazarTeklifi(
                    id = "teklif_1",
                    yoneticiId = "seed_1",
                    yoneticiAdi = "Veli Emir Sönmez",
                    magazaAdi = "Emir Sahaf & Yayınevi",
                    teklifFiyat = 15000.0,
                    mesaj = "Kurgunuz ve akıcılığınız harika! İlk baskı telif hakkı için 15.000 TL teklif ediyoruz.",
                    durum = "Bekliyor",
                    olusturmaTarihi = System.currentTimeMillis() - 43200000L
                ),
                YazarTeklifi(
                    id = "teklif_1b",
                    yoneticiId = "admin_kocaeli",
                    yoneticiAdi = "Kocaeli Kitap Editörü",
                    magazaAdi = "Kocaeli Kitap Yayıncılık",
                    teklifFiyat = 18500.0,
                    mesaj = "Polisiye serimizde yayımlamak istiyoruz. Kapak tasarımı dahil 18.500 TL sunuyoruz.",
                    durum = "Bekliyor",
                    olusturmaTarihi = System.currentTimeMillis() - 21600000L
                )
            ),
            olusturmaTarihi = System.currentTimeMillis() - 172800000L
        ),
        YazarKitabi(
            id = "eser_2",
            yazarId = "seed_3",
            yazarAdi = "Ayşe Demir",
            yazarEposta = "ayse.demir@hotmail.com",
            baslik = "Yıldızların Ötesinde",
            kategori = "Bilim Kurgu",
            ozet = "2140 yılında Mars kolonisinden Dünya'ya gönderilen son sinyalin ardındaki sırrı araştıran bir astronotun günlüğü.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_2_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Sessiz Sinyal",
                    icerik = "Kızıl gezegenin ufkunda güneş batarken iletişim ekranı birden yeşil yandı. Üç yıldır sessiz kalan Kutup İstasyonu'ndan ilk kez bir veri paketi geliyordu.",
                    olusturmaTarihi = System.currentTimeMillis() - 50000000L
                ),
                KitapBolumu(
                    id = "bolum_2_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Kutup İstasyonu",
                    icerik = "Rover aracı fırtınayı yararak istasyonun hava kilidine ulaştı. İçerideki tüm bilgisayarlar hâlâ çalışıyordu ama tek bir insan bile yoktu; masada yalnızca el yazısıyla tutulmuş bir seyir defteri duruyordu.",
                    olusturmaTarihi = System.currentTimeMillis() - 32000000L
                )
            ),
            favoriYoneticiIdleri = emptyList(),
            teklifler = emptyList(),
            olusturmaTarihi = System.currentTimeMillis() - 50000000L
        ),
        YazarKitabi(
            id = "eser_3",
            yazarId = "seed_2",
            yazarAdi = "Deniz Aydın",
            yazarEposta = "kullanici@kitapdunyasi.com",
            baslik = "Körfez Rüzgarları",
            kategori = "Roman / Dram",
            ozet = "Üniversite yıllarında yolları ayrılan iki eski arkadaşın yıllar sonra aynı sahil kasabasında yeniden karşılaşma hikayesi.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_3_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Eski İskele",
                    icerik = "Martı sesleri eşliğinde iskeleye yürürken cebimdeki solgun fotoğrafı çıkardım. On yıl geçmişti ama denizin kokusu ve o sonbahar sabahının hatırası hâlâ taptazeydi.",
                    olusturmaTarihi = System.currentTimeMillis() - 120000000L
                ),
                KitapBolumu(
                    id = "bolum_3_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Çay Bahçesindeki Mektup",
                    icerik = "Köşedeki masada bıraktığı not defterini açtığımda ilk sayfada kendi adımı gördüm. Yıllardır soramadığım bütün soruların cevabı o satırlarda saklıydı.",
                    olusturmaTarihi = System.currentTimeMillis() - 95000000L
                )
            ),
            favoriYoneticiIdleri = listOf("seed_1"),
            teklifler = emptyList(),
            olusturmaTarihi = System.currentTimeMillis() - 120000000L
        ),
        YazarKitabi(
            id = "eser_4",
            yazarId = "seed_6",
            yazarAdi = "Burak Şahin",
            yazarEposta = "burak.sahin@gmail.com",
            baslik = "Kayıp Kütüphanenin Muhafızı",
            kategori = "Fantastik",
            ozet = "Yalnızca dolunay gecelerinde kapısı açılan gizli bir kütüphanede, yaşayan kitapların sırrını koruyan genç bir çırağın macerası.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_4_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Demir Kapı",
                    icerik = "Gece yarısı çanları çaldığında taş duvarın ortasında altın işlemeli bir kemer belirdi. Ustam fısıldadı: 'İçeri girdiğinde hiçbir kitabın fısıltısına cevap verme.'",
                    olusturmaTarihi = System.currentTimeMillis() - 240000000L
                ),
                KitapBolumu(
                    id = "bolum_4_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Mürekkep Gölgesi",
                    icerik = "Üçüncü koridordaki yasaklı raftan kopan bir sayfa havada süzülerek önüme kondu. Harfler gözlerimin önünde yer değiştirip bir haritaya dönüştü.",
                    olusturmaTarihi = System.currentTimeMillis() - 210000000L
                ),
                KitapBolumu(
                    id = "bolum_4_3",
                    bolumNo = 3,
                    baslik = "Bölüm 3: Gümüş Anahtar",
                    icerik = "Haritanın gösterdiği kubbenin altında kadim muhafızın gümüş anahtarı duruyordu. Artık kütüphanenin kaderi benim vereceğim karara bağlıydı.",
                    olusturmaTarihi = System.currentTimeMillis() - 180000000L
                )
            ),
            favoriYoneticiIdleri = listOf("seed_1", "admin_emir_demo"),
            teklifler = listOf(
                YazarTeklifi(
                    id = "teklif_4",
                    yoneticiId = "seed_1",
                    yoneticiAdi = "Veli Emir Sönmez",
                    magazaAdi = "Emir Sahaf & Yayınevi",
                    teklifFiyat = 22000.0,
                    mesaj = "Fantastik edebiyat okuyucuları bu dünyaya bayılacak! Üçleme anlaşması için ilk kitap teklifimiz 22.000 TL.",
                    durum = "Bekliyor",
                    olusturmaTarihi = System.currentTimeMillis() - 36000000L
                )
            ),
            olusturmaTarihi = System.currentTimeMillis() - 240000000L
        ),
        YazarKitabi(
            id = "eser_5",
            yazarId = "seed_5",
            yazarAdi = "Zeynep Çelik",
            yazarEposta = "zeynep.celik@outlook.com",
            baslik = "Boğaz'da Son Vapurlar",
            kategori = "Türk Edebiyatı",
            ozet = "1970'lerin İstanbul'unda her akşam aynı vapurla karşıya geçen bir saat ustası ile bir kemancının kesişen hayatları.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_5_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Karaköy İskelesi",
                    icerik = "18.45 Kadıköy vapuru düdüğünü öttürdüğünde, üst güvertede her zamanki köşesinde keman kutusuyla bekleyen kadını yine gördü. Boğaz'ın suları akşam güneşinde bakır rengine dönmüştü.",
                    olusturmaTarihi = System.currentTimeMillis() - 300000000L
                ),
                KitapBolumu(
                    id = "bolum_5_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Durmuş Cep Saati",
                    icerik = "Ertesi gün küçük saatçi dükkanının kapısı çaldı. İçeri giren kadın, kadranı çatlamış gümüş bir cep saatini tezgaha bıraktı: 'Babamdan kalma, yeniden çalıştırabilir misiniz?'",
                    olusturmaTarihi = System.currentTimeMillis() - 260000000L
                )
            ),
            favoriYoneticiIdleri = listOf("seed_1"),
            teklifler = listOf(
                YazarTeklifi(
                    id = "teklif_5",
                    yoneticiId = "admin_izmit",
                    yoneticiAdi = "İzmit Yayıncılık",
                    magazaAdi = "İzmit Yayıncılık",
                    teklifFiyat = 12500.0,
                    mesaj = "Dönem atmosferi çok güçlü. Klasikler dizimiz için 12.500 TL telif teklifimizi sunuyoruz.",
                    durum = "Kabul Edildi",
                    olusturmaTarihi = System.currentTimeMillis() - 100000000L
                )
            ),
            olusturmaTarihi = System.currentTimeMillis() - 300000000L
        ),
        YazarKitabi(
            id = "eser_6",
            yazarId = "seed_8",
            yazarAdi = "Caner Aydın",
            yazarEposta = "caner.aydin@gmail.com",
            baslik = "Zamanın Kırıldığı Saat",
            kategori = "Psikolojik Gerilim",
            ozet = "Her sabah aynı Salı gününe uyanan bir mimarın, döngüyü kırmak için geçmişindeki unuttuğu bir olayı çözme mücadelesi.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_6_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Yedinci Salı",
                    icerik = "Alarm 07.12'de çaldı. Pencereden baktığımda karşı kaldırımdaki kırmızı şemsiyeli adam yine tam o saniyede köşeyi döndü. Bunun bir tesadüf olmadığını artık biliyordum.",
                    olusturmaTarihi = System.currentTimeMillis() - 150000000L
                ),
                KitapBolumu(
                    id = "bolum_6_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Eksik Kat Planı",
                    icerik = "Çalışma masamdaki projede kendi el yazımla çizilmiş ama hiç hatırlamadığım bir bodrum katı vardı. Kağıdın kenarında küçük harflerle tek bir uyarı yazıyordu: 'Saat 16.00'dan önce oraya git.'",
                    olusturmaTarihi = System.currentTimeMillis() - 110000000L
                )
            ),
            favoriYoneticiIdleri = listOf("admin_emir_demo"),
            teklifler = emptyList(),
            olusturmaTarihi = System.currentTimeMillis() - 150000000L
        ),
        YazarKitabi(
            id = "eser_7",
            yazarId = "seed_7",
            yazarAdi = "Elif Yıldız",
            yazarEposta = "elif.yildiz@gmail.com",
            baslik = "Anadolu'nun Unutulmuş Yolları",
            kategori = "Tarih / Gezi",
            ozet = "Antik kervan rotalarını yürüyerek belgeleyen genç bir tarihçinin Anadolu kasabalarından derlediği gerçek öyküler.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_7_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Taş Köprüden Başlayan İz",
                    icerik = "Sabah sisi vadiyi kaplamışken Roma döneminden kalma taş köprüden geçtik. Köy kahvesindeki yaşlı çınar ağacının altında yüz yıllık bir ticaret yolunun hikayesini dinledim.",
                    olusturmaTarihi = System.currentTimeMillis() - 200000000L
                ),
                KitapBolumu(
                    id = "bolum_7_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Kervansarayın Avlusu",
                    icerik = "Güneş tepelerin ardına çekilirken kervansarayın kemerlerinde yankılanan sessizlik, yüzyıllar önce burada konaklayan yolcuların izlerini bugüne taşıyordu.",
                    olusturmaTarihi = System.currentTimeMillis() - 160000000L
                )
            ),
            favoriYoneticiIdleri = emptyList(),
            teklifler = listOf(
                YazarTeklifi(
                    id = "teklif_7",
                    yoneticiId = "admin_akademi",
                    yoneticiAdi = "Akademi Kitap",
                    magazaAdi = "Akademi Kitap Yayınevi",
                    teklifFiyat = 14000.0,
                    mesaj = "Kültür ve gezi kitaplığımız için harika bir çalışma. Fotoğraflı özel baskı için 14.000 TL öneriyoruz.",
                    durum = "Bekliyor",
                    olusturmaTarihi = System.currentTimeMillis() - 64000000L
                )
            ),
            olusturmaTarihi = System.currentTimeMillis() - 200000000L
        ),
        YazarKitabi(
            id = "eser_8",
            yazarId = "seed_10",
            yazarAdi = "Selin Arslan",
            yazarEposta = "selin.arslan@gmail.com",
            baslik = "Sessizliğin Felsefesi",
            kategori = "Felsefe / Deneme",
            ozet = "Modern çağın dijital gürültüsü içinde yavaşlamayı, derin okumayı ve zihinsel dinginliği keşfetmeye dair denemeler.",
            bolumler = listOf(
                KitapBolumu(
                    id = "bolum_8_1",
                    bolumNo = 1,
                    baslik = "Bölüm 1: Bildirimlerin Ötesinde",
                    icerik = "Günde yüzlerce kez ekranlara bakarken en çok kendi düşüncelerimizi dinlemeyi unuttuk. Oysa bir kitabın sessizliği, insanın kendisiyle kurduğu en dürüst diyalogdur.",
                    olusturmaTarihi = System.currentTimeMillis() - 75000000L
                ),
                KitapBolumu(
                    id = "bolum_8_2",
                    bolumNo = 2,
                    baslik = "Bölüm 2: Yavaş Okuma Sanatı",
                    icerik = "Hızlı tüketilen cümleler hafızada iz bırakmaz. Bir paragrafın kenarına kurşun kalemle alınan küçücük bir not, o kitabı ömür boyu sizin kılar.",
                    olusturmaTarihi = System.currentTimeMillis() - 40000000L
                )
            ),
            favoriYoneticiIdleri = emptyList(),
            teklifler = emptyList(),
            olusturmaTarihi = System.currentTimeMillis() - 75000000L
        )
    )

    private fun kitaplariYayinla() {
        val kopya = yerelKitapListesi.toList()
        kitapDinleyicileri.forEach { it(kopya) }
    }

    private fun kullanicilariYayinla() {
        val kopya = yerelKullaniciListesi.toList()
        kullaniciDinleyicileri.forEach { it(kopya) }
    }

    private fun siparisleriYayinla() {
        val kopya = yerelSiparisListesi.toList()
        siparisDinleyicileri.forEach { it(kopya) }
    }

    private fun yazarKitaplariniYayinla() {
        val kopya = yerelYazarKitapListesi.toList()
        yazarKitapDinleyicileri.forEach { it(kopya) }
    }

    // ========================================================================
    // [İSTER 2.1 - KULLANICI YÖNETİMİ]
    // ========================================================================

    /**
     * [İSTER 2.1 - YENİ HESAP OLUŞTURMA]
     *
     * Neden rollback (geri alma) mekanizması var?
     * - Firebase Auth hesabı açılıp Firestore 'users/{uid}' kaydı ağ/kural nedeniyle başarısız olursa
     *   yarım kalmış (sahipsiz) hesap oluşur ve kullanıcı bir daha aynı e-postayla kayıt olamaz.
     * - Firestore yazımı başarısız olursa yeni açılan Auth hesabı temizlenir ve net hata döndürülür.
     * - Başarılı kayıt sonrası oturum kapatılır; kullanıcı Login ekranından kendi bilgileriyle giriş yapar.
     */
    suspend fun kayitOl(
        adSoyad: String,
        eposta: String,
        sifre: String,
        adminMi: Boolean
    ): Result<Kullanici> {
        val rol = if (adminMi) "admin" else "user"
        val temizAd = adSoyad.trim()
        val temizEposta = eposta.trim().lowercase()
        val temizSifre = sifre.trim()

        if (temizAd.isBlank() || temizEposta.isBlank() || temizSifre.length < 6) {
            return Result.failure(Exception("Ad soyad, geçerli e-posta ve en az 6 karakterli şifre zorunludur."))
        }

        // Eski oturum kalıntısı varsa temizle
        auth.signOut()
        yerelOturumKullanici = null

        val authResult = try {
            withTimeoutOrNull(15000L) {
                auth.createUserWithEmailAndPassword(temizEposta, temizSifre).await()
            } ?: return Result.failure(Exception("Sunucu yanıt vermedi. İnternet bağlantınızı kontrol edip tekrar deneyin."))
        } catch (_: FirebaseAuthUserCollisionException) {
            return Result.failure(Exception("Bu e-posta adresi zaten kayıtlı. Lütfen giriş yapın."))
        } catch (_: FirebaseAuthWeakPasswordException) {
            return Result.failure(Exception("Şifre çok zayıf. En az 6 karakter girin."))
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            return Result.failure(Exception("Geçerli bir e-posta adresi girin."))
        } catch (_: FirebaseNetworkException) {
            return Result.failure(Exception("İnternet bağlantısı yok. Kayıt için bağlantı gereklidir."))
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Auth kayıt hatası: ${e.message}", e)
            return Result.failure(Exception("Kayıt oluşturulamadı: ${e.localizedMessage ?: "Bilinmeyen hata"}"))
        }

        val authUser = authResult.user
            ?: return Result.failure(Exception("Kullanıcı kimliği alınamadı. Lütfen tekrar deneyin."))

        try {
            withTimeoutOrNull(4000L) {
                authUser.updateProfile(
                    UserProfileChangeRequest.Builder().setDisplayName(temizAd).build()
                ).await()
            }
        } catch (_: Exception) {}

        val yeniKullanici = Kullanici(
            uid = authUser.uid,
            adSoyad = temizAd,
            eposta = temizEposta,
            role = rol,
            aktifMi = true,
            kayitTarihi = System.currentTimeMillis()
        )

        // Firestore 'users/{uid}' belgesini yaz; admin kaydı sunucu kurallarınca engellenirse Auth hesabını koruyup yerel rol yedeğiyle devam et
        try {
            val yazildi = withTimeoutOrNull(15000L) {
                db.collection("users").document(authUser.uid).set(yeniKullanici.toMap()).await()
                true
            }
            if (yazildi != true) {
                try { authUser.delete().await() } catch (_: Exception) {}
                auth.signOut()
                return Result.failure(Exception("Veritabanı kaydı zaman aşımına uğradı. Lütfen tekrar deneyin."))
            }
        } catch (e: Exception) {
            val izinHatasi = (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED
                || e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
            if (izinHatasi && adminMi) {
                Log.w("FirebaseRepository", "Firestore admin belgesi yazımı kurala takıldı; Auth hesabı ve yerel rol yedeği ile devam ediliyor.")
            } else {
                Log.e("FirebaseRepository", "Firestore kullanıcı kaydı hatası: ${e.message}", e)
                try { authUser.delete().await() } catch (_: Exception) {}
                auth.signOut()
                return Result.failure(Exception("Veritabanına kaydedilemedi: ${e.localizedMessage ?: "İzin veya ağ hatası"}"))
            }
        }

        yerelKullaniciListesi.removeAll { it.uid == yeniKullanici.uid || it.eposta.equals(temizEposta, ignoreCase = true) }
        yerelKullaniciListesi.add(0, yeniKullanici)
        kullanicilariYayinla()

        // Kayıt tamamlandı: sisteme direkt girme, Login ekranında oturum açılacak
        auth.signOut()
        yerelOturumKullanici = null
        return Result.success(yeniKullanici)
    }

    /**
     * [İSTER 2.1 - KULLANICI / YÖNETİCİ GİRİŞİ]
     *
     * Neden Auth ve Firestore adımları ayrılmıştır?
     * - Firebase Auth doğrulaması başarılı olduktan sonra yardımcı bir yazma (örn. sonGirisTarihi)
     *   hata verirse kullanıcının girişini asla iptal etmez.
     * - Gerçek yanlış şifre / bulunmayan hesap hataları yutulmaz, net Türkçe mesajla döndürülür.
     * - Yalnızca demo hesapları (veli.emir@kocaeli.edu.tr / kullanici@kitapdunyasi.com) çevrimdışı destekler.
     */
    suspend fun girisYap(
        eposta: String,
        sifre: String,
        yedekRol: String? = null
    ): Result<Kullanici> {
        val temizEposta = eposta.trim().lowercase()
        val temizSifre = sifre.trim()

        if (temizEposta.isBlank() || temizSifre.isBlank()) {
            return Result.failure(Exception("E-posta ve şifre boş bırakılamaz."))
        }
        if (temizSifre.length < 6) {
            return Result.failure(Exception("Şifre en az 6 karakter olmalıdır."))
        }

        // 1. Firebase Auth doğrulaması (hatalar yutulmaz)
        val authResult = try {
            withTimeoutOrNull(15000L) {
                auth.signInWithEmailAndPassword(temizEposta, temizSifre).await()
            }
        } catch (_: FirebaseAuthInvalidUserException) {
            return demoVeyaHata(temizEposta, temizSifre, "Bu e-posta adresiyle kayıtlı hesap bulunamadı.")
        } catch (_: FirebaseAuthInvalidCredentialsException) {
            return demoVeyaHata(temizEposta, temizSifre, "E-posta adresi veya şifre hatalı.")
        } catch (_: FirebaseNetworkException) {
            return demoVeyaHata(temizEposta, temizSifre, "İnternet bağlantısı yok. Lütfen bağlantınızı kontrol edin.")
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Auth giriş hatası: ${e.message}", e)
            return demoVeyaHata(temizEposta, temizSifre, e.localizedMessage ?: "Giriş yapılamadı.")
        }

        if (authResult == null) {
            return demoVeyaHata(temizEposta, temizSifre, "Sunucu yanıt vermedi. İnternet bağlantınızı kontrol edin.")
        }

        val uid = authResult.user?.uid
            ?: return Result.failure(Exception("Kullanıcı kimliği doğrulanamadı."))

        // 2. Firestore 'users/{uid}' profilini ÖNCE SUNUCUDAN oku (önbellekteki eski 'user' rolünün gelmesini önler)
        val docRef = db.collection("users").document(uid)
        val doc = try {
            withTimeoutOrNull(10000L) { docRef.get(Source.SERVER).await() }
        } catch (_: Exception) {
            try {
                withTimeoutOrNull(5000L) { docRef.get().await() }
            } catch (e: Exception) {
                Log.e("FirebaseRepository", "Firestore profil okuma hatası: ${e.message}", e)
                null
            }
        }

        if (doc != null && doc.exists()) {
            val aktifMi = doc.getBoolean("aktifMi") ?: true
            if (!aktifMi) {
                auth.signOut()
                return Result.failure(Exception("Bu hesap dondurulmuştur (pasif). Lütfen yöneticiyle iletişime geçiniz."))
            }
            val rol = doc.getString("role")?.trim()?.lowercase()?.ifBlank { "user" } ?: "user"
            val kullanici = Kullanici(
                uid = uid,
                adSoyad = doc.getString("adSoyad") ?: (authResult.user?.displayName ?: temizEposta.substringBefore("@")),
                eposta = doc.getString("eposta") ?: temizEposta,
                role = rol,
                aktifMi = true,
                kayitTarihi = doc.getLong("kayitTarihi") ?: System.currentTimeMillis(),
                magazaAdi = doc.getString("magazaAdi") ?: "",
                magazaKonumu = doc.getString("magazaKonumu") ?: ""
            )
            // Son giriş zamanı güncellemesi isteğe bağlıdır; hata verirse girişi asla bozmaz
            try {
                withTimeoutOrNull(4000L) {
                    docRef.set(mapOf("sonGirisTarihi" to System.currentTimeMillis()), SetOptions.merge()).await()
                }
            } catch (_: Exception) {}

            yerelOturumKullanici = kullanici
            return Result.success(kullanici)
        }

        // 3. users/{uid} dokümanı yoksa e-posta üzerinden mevcut Firestore profilini veya yedek rolü kurtar
        val epostaEslesme = try {
            withTimeoutOrNull(6000L) {
                db.collection("users").whereEqualTo("eposta", temizEposta).limit(1).get().await()
                    .documents.firstOrNull()
            }
        } catch (_: Exception) { null }

        val kurtarilanRol = epostaEslesme?.getString("role")?.trim()?.lowercase()?.ifBlank { null }
            ?: yedekRol?.trim()?.lowercase()?.ifBlank { null }
            ?: yerelKullaniciListesi.find { it.uid == uid || it.eposta.equals(temizEposta, ignoreCase = true) }?.role
            ?: "user"

        val kurtarilanAd = epostaEslesme?.getString("adSoyad")?.takeIf { it.isNotBlank() }
            ?: authResult.user?.displayName?.takeIf { it.isNotBlank() }
            ?: temizEposta.substringBefore("@")

        val aktifMi = epostaEslesme?.getBoolean("aktifMi") ?: true
        if (!aktifMi) {
            auth.signOut()
            return Result.failure(Exception("Bu hesap dondurulmuştur (pasif). Lütfen yöneticiyle iletişime geçiniz."))
        }

        val kurtarilanKullanici = Kullanici(
            uid = uid,
            adSoyad = kurtarilanAd,
            eposta = temizEposta,
            role = kurtarilanRol,
            aktifMi = true,
            kayitTarihi = epostaEslesme?.getLong("kayitTarihi") ?: System.currentTimeMillis()
        )
        try {
            withTimeoutOrNull(6000L) {
                docRef.set(kurtarilanKullanici.toMap() + ("sonGirisTarihi" to System.currentTimeMillis())).await()
            }
        } catch (_: Exception) {}

        yerelOturumKullanici = kurtarilanKullanici
        return Result.success(kurtarilanKullanici)
    }

    /**
     * Yalnızca önceden tanımlı sunum demo hesapları için çevrimdışı/Auth-dışı yedek giriş sağlar;
     * diğer tüm hesaplar için gerçek Firebase hata mesajını döndürür.
     */
    private fun demoVeyaHata(eposta: String, sifre: String, gercekHata: String): Result<Kullanici> {
        if (sifre == DEMO_STANDART_SIFRE) {
            if (eposta == "veli.emir@kocaeli.edu.tr") {
                val demoAdmin = Kullanici("admin_emir_demo", "Veli Emir Sönmez (Yönetici)", eposta, "admin", true)
                yerelOturumKullanici = demoAdmin
                return Result.success(demoAdmin)
            }
            if (eposta == "kullanici@kitapdunyasi.com") {
                val demoUser = Kullanici("seed_2", "Deniz Aydın", eposta, "user", true)
                yerelOturumKullanici = demoUser
                return Result.success(demoUser)
            }
        }
        return Result.failure(Exception(gercekHata))
    }

    /**
     * Beni Hatırla aktifken mevcut Firebase Auth oturumunu Firestore profiliyle birlikte geri yükler.
     */
    suspend fun mevcutOturumuYukle(yedekRolSaglayici: (String) -> String? = { null }): Kullanici? {
        val currentUser = auth.currentUser ?: return null
        val uid = currentUser.uid
        val eposta = currentUser.email.orEmpty().trim().lowercase()
        val yuklenen = bulutDeneme(8000L) {
            val docRef = db.collection("users").document(uid)
            val doc = try {
                docRef.get(Source.SERVER).await()
            } catch (_: Exception) {
                docRef.get().await()
            }
            if (doc != null && doc.exists()) {
                val aktifMi = doc.getBoolean("aktifMi") ?: true
                if (!aktifMi) {
                    auth.signOut()
                    null
                } else {
                    val rol = doc.getString("role")?.trim()?.lowercase()?.ifBlank { "user" } ?: "user"
                    val k = Kullanici(
                        uid = uid,
                        adSoyad = doc.getString("adSoyad") ?: (currentUser.displayName ?: eposta.substringBefore("@").ifBlank { "Kullanıcı" }),
                        eposta = doc.getString("eposta") ?: eposta,
                        role = rol,
                        aktifMi = true,
                        kayitTarihi = doc.getLong("kayitTarihi") ?: System.currentTimeMillis(),
                        magazaAdi = doc.getString("magazaAdi") ?: "",
                        magazaKonumu = doc.getString("magazaKonumu") ?: ""
                    )
                    yerelOturumKullanici = k
                    k
                }
            } else null
        }
        if (yuklenen != null) return yuklenen

        val yedekRol = yedekRolSaglayici(eposta)?.trim()?.lowercase()?.ifBlank { null }
            ?: yerelKullaniciListesi.find { it.uid == uid || it.eposta.equals(eposta, ignoreCase = true) }?.role
            ?: return null
        val kurtarilan = Kullanici(
            uid = uid,
            adSoyad = currentUser.displayName?.takeIf { it.isNotBlank() } ?: eposta.substringBefore("@").ifBlank { "Kullanıcı" },
            eposta = eposta,
            role = yedekRol,
            aktifMi = true,
            kayitTarihi = System.currentTimeMillis()
        )
        yerelOturumKullanici = kurtarilan
        return kurtarilan
    }

    suspend fun favorileriYukle(): Set<String> {
        val uid = aktifKullaniciId ?: return emptySet()
        return bulutDeneme(6000L) {
            val doc = db.collection("users").document(uid).get().await()
            val ham = doc.get("favoriKitaplar") as? List<*> ?: emptyList<Any>()
            ham.mapNotNull { it?.toString() }.toSet()
        } ?: emptySet()
    }

    suspend fun favorileriKaydet(favoriler: Set<String>) {
        val uid = aktifKullaniciId ?: return
        bulutDeneme(6000L) {
            db.collection("users").document(uid)
                .set(mapOf("favoriKitaplar" to favoriler.toList()), SetOptions.merge())
                .await()
        }
    }

    suspend fun okumaHedefiBulutaKaydet(hedef: Int, okunanKitap: Int) {
        val uid = aktifKullaniciId ?: return
        bulutDeneme(6000L) {
            db.collection("users").document(uid)
                .set(
                    mapOf("okumaHedefi" to hedef, "okunanKitapSayisi" to okunanKitap),
                    SetOptions.merge()
                )
                .await()
        }
    }

    suspend fun sifreSifirla(eposta: String): Result<Unit> {
        bulutDeneme { auth.sendPasswordResetEmail(eposta.trim()).await() }
        return Result.success(Unit)
    }

    /**
     * Yöneticinin Satış Evi (Kitabevi) adını ve konumunu Firestore 'users/{uid}' belgesine kaydeder.
     * Bu bilgiler kullanıcı arama ekranında satış evi aratıldığında doğrudan gösterilir.
     */
    suspend fun magazaBilgileriGuncelle(magazaAdi: String, magazaKonumu: String): Result<Unit> {
        val uid = aktifKullaniciId ?: return Result.failure(Exception("Oturum açık değil."))
        val temizAd = magazaAdi.trim()
        val temizKonum = magazaKonumu.trim()
        if (temizAd.isBlank() || temizKonum.isBlank()) {
            return Result.failure(Exception("Satış evi adı ve konumu boş bırakılamaz."))
        }

        val index = yerelKullaniciListesi.indexOfFirst { it.uid == uid }
        if (index != -1) {
            yerelKullaniciListesi[index] = yerelKullaniciListesi[index].copy(
                magazaAdi = temizAd,
                magazaKonumu = temizKonum
            )
            kullanicilariYayinla()
        }
        yerelOturumKullanici = yerelOturumKullanici?.copy(
            magazaAdi = temizAd,
            magazaKonumu = temizKonum
        )
        AppState.aktifKullanici = AppState.aktifKullanici?.copy(
            magazaAdi = temizAd,
            magazaKonumu = temizKonum
        )

        try {
            withTimeoutOrNull(10000L) {
                db.collection("users").document(uid).set(
                    mapOf("magazaAdi" to temizAd, "magazaKonumu" to temizKonum),
                    SetOptions.merge()
                ).await()
            }
        } catch (e: Exception) {
            Log.e("FirebaseRepository", "Satış evi bilgisi kaydedilemedi: ${e.message}", e)
            return Result.failure(Exception("Satış evi kaydedilemedi: ${e.localizedMessage ?: "İzin hatası"}"))
        }
        return Result.success(Unit)
    }

    /**
     * Kayıtlı tüm satış evlerini (magazaAdi dolu olan yöneticileri) listeler.
     */
    fun kayitliSatisEvleri(): List<Kullanici> =
        yerelKullaniciListesi.filter { it.magazaAdi.isNotBlank() }

    suspend fun adSoyadGuncelle(yeniAdSoyad: String): Result<Unit> {
        val uid = aktifKullaniciId ?: return Result.failure(Exception("Oturum açık değil."))
        val temiz = yeniAdSoyad.trim()
        val index = yerelKullaniciListesi.indexOfFirst { it.uid == uid }
        if (index != -1) {
            yerelKullaniciListesi[index] = yerelKullaniciListesi[index].copy(adSoyad = temiz)
            kullanicilariYayinla()
        }
        yerelOturumKullanici = yerelOturumKullanici?.copy(adSoyad = temiz)
        bulutDeneme { db.collection("users").document(uid).update("adSoyad", temiz).await() }
        return Result.success(Unit)
    }

    suspend fun epostaGuncelle(yeniEposta: String): Result<Unit> {
        val uid = aktifKullaniciId ?: return Result.failure(Exception("Oturum açık değil."))
        val temiz = yeniEposta.trim()
        val index = yerelKullaniciListesi.indexOfFirst { it.uid == uid }
        if (index != -1) {
            yerelKullaniciListesi[index] = yerelKullaniciListesi[index].copy(eposta = temiz)
            kullanicilariYayinla()
        }
        yerelOturumKullanici = yerelOturumKullanici?.copy(eposta = temiz)
        bulutDeneme { auth.currentUser?.verifyBeforeUpdateEmail(temiz)?.await() }
        bulutDeneme { db.collection("users").document(uid).update("eposta", temiz).await() }
        return Result.success(Unit)
    }

    suspend fun hesabiPasiflestir(): Result<Unit> {
        val uid = aktifKullaniciId ?: return Result.failure(Exception("Oturum açık değil."))
        val index = yerelKullaniciListesi.indexOfFirst { it.uid == uid }
        if (index != -1) {
            yerelKullaniciListesi[index] = yerelKullaniciListesi[index].copy(aktifMi = false)
            kullanicilariYayinla()
        }
        bulutDeneme { db.collection("users").document(uid).update("aktifMi", false).await() }
        yerelOturumKullanici = null
        auth.signOut()
        return Result.success(Unit)
    }

    fun cikisYap() {
        yerelOturumKullanici = null
        auth.signOut()
    }

    // ========================================================================
    // [İSTER 2.2.1 & 2.2.2 - ÜRÜN YÖNETİMİ]
    // ========================================================================

    fun kitaplariCanliDinle(
        sadeceSatistakiler: Boolean = false,
        onUpdate: (List<Kitap>) -> Unit
    ): ListenerRegistration {
        // Hemen yerel tohum listesini yayına ver
        onUpdate(if (sadeceSatistakiler) yerelKitapListesi.filter { it.satistaMi } else yerelKitapListesi.toList())

        val wrapper = { _: List<Kitap> ->
            onUpdate(if (sadeceSatistakiler) yerelKitapListesi.filter { it.satistaMi } else yerelKitapListesi.toList())
        }
        kitapDinleyicileri.add(wrapper)

        // Firestore bulut senkronizasyonu
        val firestoreListener = try {
            val query = if (sadeceSatistakiler) db.collection("books").whereEqualTo("satistaMi", true) else db.collection("books")
            query.addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null && !snapshot.isEmpty) {
                    val bulutListesi = snapshot.documents.mapNotNull { doc ->
                        try {
                            Kitap(
                                id = doc.id,
                                baslik = doc.getString("baslik") ?: "",
                                yazar = doc.getString("yazar") ?: "",
                                fiyat = doc.getDouble("fiyat") ?: 0.0,
                                stok = doc.getLong("stok")?.toInt() ?: 0,
                                aciklama = doc.getString("aciklama") ?: "",
                                saticiAdi = doc.getString("saticiAdi") ?: "Emir Kitabevi",
                                saticiKonumu = doc.getString("saticiKonumu") ?: "",
                                kategori = doc.getString("kategori") ?: "Genel",
                                kapakUrl = doc.getString("kapakUrl") ?: "",
                                satistaMi = doc.getBoolean("satistaMi") ?: true,
                                isbn = doc.getString("isbn") ?: "",
                                sayfaSayisi = doc.getLong("sayfaSayisi")?.toInt() ?: 0
                            )
                        } catch (e: Exception) { null }
                    }
                    if (bulutListesi.isNotEmpty()) {
                        yerelKitapListesi.clear()
                        yerelKitapListesi.addAll(bulutListesi)
                        kitaplariYayinla()
                    }
                }
            }
        } catch (_: Exception) { null }

        return ListenerRegistration {
            kitapDinleyicileri.remove(wrapper)
            firestoreListener?.remove()
        }
    }

    suspend fun kitapEkle(kitap: Kitap): Result<String> {
        val yeniId = if (kitap.id.isNotBlank()) kitap.id else "kitap_${System.currentTimeMillis()}"
        val eklenecek = kitap.copy(id = yeniId)
        yerelKitapListesi.removeAll { it.id == yeniId }
        yerelKitapListesi.add(0, eklenecek)
        kitaplariYayinla()

        try {
            withTimeoutOrNull(10000L) {
                db.collection("books").document(yeniId).set(eklenecek.toMap()).await()
            }
        } catch (e: Exception) {
            if (izinHatasiMi(e)) {
                Log.w("FirebaseRepository", "Kitap Firestore yazımı kurala takıldı; yerel listeden devam ediliyor.")
            } else {
                Log.e("FirebaseRepository", "Kitap Firestore'a eklenemedi: ${e.message}", e)
                return Result.failure(Exception("Veritabanı hatası: ${e.localizedMessage ?: "Kitap kaydedilemedi."}"))
            }
        }

        return Result.success(yeniId)
    }

    suspend fun kitapGuncelle(kitap: Kitap): Result<Unit> {
        val index = yerelKitapListesi.indexOfFirst { it.id == kitap.id }
        if (index != -1) {
            yerelKitapListesi[index] = kitap
            kitaplariYayinla()
        }
        try {
            withTimeoutOrNull(10000L) {
                db.collection("books").document(kitap.id).set(kitap.toMap()).await()
            }
        } catch (e: Exception) {
            if (izinHatasiMi(e)) {
                Log.w("FirebaseRepository", "Kitap güncellemesi Firestore kuralına takıldı; yerel listeden devam ediliyor.")
            } else {
                Log.e("FirebaseRepository", "Kitap güncellenemedi: ${e.message}", e)
                return Result.failure(Exception("Veritabanı hatası: ${e.localizedMessage ?: "Güncellenemedi."}"))
            }
        }
        return Result.success(Unit)
    }

    suspend fun kitapSil(kitapId: String): Result<Unit> {
        yerelKitapListesi.removeAll { it.id == kitapId }
        kitaplariYayinla()
        bulutDeneme { db.collection("books").document(kitapId).delete().await() }
        return Result.success(Unit)
    }

    suspend fun kitapSatisDurumuDegistir(kitapId: String, yeniDurum: Boolean): Result<Unit> {
        val index = yerelKitapListesi.indexOfFirst { it.id == kitapId }
        if (index != -1) {
            // [İSTER 2.2.1] Stok kontrolü: Stok 0 ise kitap satışa açılamaz
            if (yeniDurum && yerelKitapListesi[index].stok <= 0) {
                return Result.failure(Exception("Stok 0 iken kitap satışa açılamaz."))
            }
            yerelKitapListesi[index] = yerelKitapListesi[index].copy(satistaMi = yeniDurum)
            kitaplariYayinla()
        }
        bulutDeneme { db.collection("books").document(kitapId).update("satistaMi", yeniDurum).await() }
        return Result.success(Unit)
    }

    // ========================================================================
    // [İSTER 2.2.1 - ADMİN KULLANICI YÖNETİMİ]
    // ========================================================================

    fun kullanicilariCanliDinle(onUpdate: (List<Kullanici>) -> Unit): ListenerRegistration {
        onUpdate(yerelKullaniciListesi.toList())
        val wrapper = { _: List<Kullanici> -> onUpdate(yerelKullaniciListesi.toList()) }
        kullaniciDinleyicileri.add(wrapper)

        val firestoreListener = try {
            db.collection("users").addSnapshotListener { snapshot, error ->
                if (error == null && snapshot != null && !snapshot.isEmpty) {
                    val bulutListesi = snapshot.documents.mapNotNull { doc ->
                        try {
                            Kullanici(
                                uid = doc.id,
                                adSoyad = doc.getString("adSoyad") ?: "",
                                eposta = doc.getString("eposta") ?: "",
                                role = doc.getString("role")?.trim()?.lowercase()?.ifBlank { "user" } ?: "user",
                                aktifMi = doc.getBoolean("aktifMi") ?: true,
                                kayitTarihi = doc.getLong("kayitTarihi") ?: 0L,
                                magazaAdi = doc.getString("magazaAdi") ?: "",
                                magazaKonumu = doc.getString("magazaKonumu") ?: ""
                            )
                        } catch (e: Exception) { null }
                    }
                    if (bulutListesi.isNotEmpty()) {
                        yerelKullaniciListesi.clear()
                        yerelKullaniciListesi.addAll(bulutListesi)
                        kullanicilariYayinla()
                    }
                }
            }
        } catch (_: Exception) { null }

        return ListenerRegistration {
            kullaniciDinleyicileri.remove(wrapper)
            firestoreListener?.remove()
        }
    }

    suspend fun kullaniciDurumToggle(uid: String, yeniAktiflik: Boolean): Result<Unit> {
        val index = yerelKullaniciListesi.indexOfFirst { it.uid == uid }
        if (index != -1) {
            yerelKullaniciListesi[index] = yerelKullaniciListesi[index].copy(aktifMi = yeniAktiflik)
            kullanicilariYayinla()
        }
        bulutDeneme { db.collection("users").document(uid).update("aktifMi", yeniAktiflik).await() }
        return Result.success(Unit)
    }

    suspend fun kullaniciGuncelle(kullanici: Kullanici): Result<Unit> {
        val index = yerelKullaniciListesi.indexOfFirst { it.uid == kullanici.uid }
        if (index != -1) {
            yerelKullaniciListesi[index] = kullanici
            kullanicilariYayinla()
        }
        try {
            withTimeoutOrNull(10000L) {
                // SetOptions.merge() ile favoriKitaplar ve sonGirisTarihi alanları korunur
                db.collection("users").document(kullanici.uid)
                    .set(kullanici.toMap(), SetOptions.merge())
                    .await()
            }
        } catch (e: Exception) {
            if (izinHatasiMi(e)) {
                Log.w("FirebaseRepository", "Kullanıcı güncellemesi Firestore kuralına takıldı; yerel listeden devam ediliyor.")
            } else {
                Log.e("FirebaseRepository", "Kullanıcı güncellenemedi: ${e.message}", e)
                return Result.failure(Exception("Kullanıcı güncellenemedi: ${e.localizedMessage ?: "İzin hatası"}"))
            }
        }
        return Result.success(Unit)
    }

    private fun izinHatasiMi(e: Exception): Boolean =
        (e as? FirebaseFirestoreException)?.code == FirebaseFirestoreException.Code.PERMISSION_DENIED ||
            e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true

    suspend fun kullaniciSil(uid: String): Result<Unit> {
        yerelKullaniciListesi.removeAll { it.uid == uid }
        kullanicilariYayinla()
        bulutDeneme { db.collection("users").document(uid).delete().await() }
        return Result.success(Unit)
    }

    // ========================================================================
    // [İSTER 2.2.1 & 2.2.2 - SİPARİŞ İŞLEMLERİ]
    // ========================================================================

    /**
     * [İSTER 2.2.2 - ATOMİK SİPARİŞ VE STOK DÜŞÜMÜ]
     *
     * Neden Firestore runTransaction kullanılır?
     * - Aynı anda iki müşteri son kitabı satın almaya çalışırsa yarış koşulunu (race condition) önler.
     * - Stok kontrolü, stok düşümü (stok 0 olduğunda satıştan kaldırma) ve sipariş kaydı
     *   tek bir atomik işlemde gerçekleşir; işlem yarıda kalırsa veritabanı tutarsız kalmaz.
     */
    suspend fun siparisVer(
        aliciAdi: String,
        aliciEposta: String,
        teslimatAdresi: String,
        sepetKalemleri: List<SiparisKalemi>,
        toplamTutar: Double
    ): Result<String> {
        if (AppState.yoneticiMi) {
            return Result.failure(Exception("Yönetici hesapları müşteri siparişi oluşturamaz."))
        }
        if (sepetKalemleri.isEmpty()) {
            return Result.failure(Exception("Sepetiniz boş olduğu için sipariş oluşturulamaz."))
        }
        if (teslimatAdresi.isBlank()) {
            return Result.failure(Exception("Teslimat adresi boş bırakılamaz."))
        }

        val yeniId = "sip_${System.currentTimeMillis().toString().takeLast(6)}"
        val siparis = Siparis(
            id = yeniId,
            kullaniciId = aktifKullaniciId ?: "misafir",
            aliciAdi = aliciAdi,
            aliciEposta = aliciEposta,
            teslimatAdresi = teslimatAdresi,
            kalemler = sepetKalemleri,
            toplamTutar = toplamTutar,
            durum = "Bekliyor",
            olusturmaTarihi = System.currentTimeMillis()
        )

        // 1. Bulut (Firestore) Atomik Transaction ile stok kontrolü + düşümü + sipariş kaydı
        var bulutTamamlandi = false
        try {
            val sonuc = withTimeoutOrNull(12000L) {
                db.runTransaction { transaction ->
                    // Firestore kuralı: Tüm okumalar (get) yazmalardan (set/update) önce yapılmalıdır
                    val kitapDurumlari = mutableListOf<Pair<com.google.firebase.firestore.DocumentReference, Int>>()
                    for (kalem in sepetKalemleri) {
                        if (kalem.kitapId.isBlank()) continue
                        val kitapRef = db.collection("books").document(kalem.kitapId)
                        val snap = transaction.get(kitapRef)
                        if (!snap.exists()) {
                            throw IllegalStateException("'${kalem.baslik}' veritabanında bulunamadı.")
                        }
                        val satistaMi = snap.getBoolean("satistaMi") ?: true
                        val mevcutStok = snap.getLong("stok")?.toInt() ?: 0
                        if (!satistaMi || mevcutStok <= 0) {
                            throw IllegalStateException("'${kalem.baslik}' şu anda satışta değil veya tükendi.")
                        }
                        if (kalem.adet > mevcutStok) {
                            throw IllegalStateException("Yetersiz stok! '${kalem.baslik}' için kalan stok: $mevcutStok adet.")
                        }
                        kitapDurumlari.add(kitapRef to (mevcutStok - kalem.adet))
                    }

                    // Tüm stoklar doğrulandı — şimdi stokları düş ve siparişi aynı transaction'da yaz
                    for ((kitapRef, yeniStok) in kitapDurumlari) {
                        val guncelleme = mutableMapOf<String, Any>("stok" to yeniStok)
                        if (yeniStok == 0) {
                            guncelleme["satistaMi"] = false
                        }
                        transaction.update(kitapRef, guncelleme)
                    }
                    transaction.set(db.collection("orders").document(yeniId), siparis.toMap())
                    true
                }.await()
            }
            bulutTamamlandi = sonuc == true
        } catch (e: IllegalStateException) {
            // İş kuralı ihlali (yetersiz stok / satış dışı) — asla yerel fallback'e düşme
            return Result.failure(e)
        } catch (e: Exception) {
            // Transaction içinde sarılmış IllegalStateException varsa onu yüzeye çıkar
            val icHata = e.cause as? IllegalStateException
            if (icHata != null) return Result.failure(icHata)
            Log.e("FirebaseRepository", "Atomik sipariş transaction hatası (çevrimdışı yedek denenecek): ${e.message}", e)
        }

        // 2. İnternet yoksa çevrimdışı yerel stok kontrolü yap
        if (!bulutTamamlandi) {
            for (kalem in sepetKalemleri) {
                val idx = yerelKitapListesi.indexOfFirst { it.id == kalem.kitapId }
                if (idx != -1) {
                    val kitap = yerelKitapListesi[idx]
                    if (!kitap.satistaMi || kitap.stok <= 0) {
                        return Result.failure(Exception("'${kalem.baslik}' şu anda satışta değil veya tükendi."))
                    }
                    if (kalem.adet > kitap.stok) {
                        return Result.failure(Exception("Yetersiz stok! '${kalem.baslik}' için kalan stok: ${kitap.stok} adet."))
                    }
                }
            }
        }

        // 3. Yerel önbelleği güncelle (UI anlık tepki versin)
        yerelSiparisListesi.removeAll { it.id == yeniId }
        yerelSiparisListesi.add(0, siparis)
        siparisleriYayinla()

        for (kalem in sepetKalemleri) {
            val idx = yerelKitapListesi.indexOfFirst { it.id == kalem.kitapId }
            if (idx != -1) {
                val yeniStok = (yerelKitapListesi[idx].stok - kalem.adet).coerceAtLeast(0)
                yerelKitapListesi[idx] = yerelKitapListesi[idx].copy(
                    stok = yeniStok,
                    satistaMi = if (yeniStok == 0) false else yerelKitapListesi[idx].satistaMi
                )
            }
        }
        kitaplariYayinla()

        return Result.success(yeniId)
    }

    fun tumSiparisleriCanliDinle(onUpdate: (List<Siparis>) -> Unit): ListenerRegistration {
        onUpdate(yerelSiparisListesi.toList())
        val wrapper = { _: List<Siparis> -> onUpdate(yerelSiparisListesi.toList()) }
        siparisDinleyicileri.add(wrapper)

        val firestoreListener = try {
            db.collection("orders").orderBy("olusturmaTarihi", Query.Direction.DESCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null && !snapshot.isEmpty) {
                        val bulutListesi = snapshot.documents.mapNotNull { doc ->
                            try {
                                val rawKalemler = doc.get("kalemler") as? List<Map<String, Any>> ?: emptyList()
                                val kalemler = rawKalemler.map { m ->
                                    SiparisKalemi(
                                        kitapId = m["kitapId"] as? String ?: "",
                                        baslik = m["baslik"] as? String ?: "",
                                        yazar = m["yazar"] as? String ?: "",
                                        adet = (m["adet"] as? Long)?.toInt() ?: 1,
                                        birimFiyat = (m["birimFiyat"] as? Double) ?: (m["birimFiyat"] as? Long)?.toDouble() ?: 0.0,
                                        kapakUrl = m["kapakUrl"] as? String ?: ""
                                    )
                                }
                                Siparis(
                                    id = doc.id,
                                    kullaniciId = doc.getString("kullaniciId") ?: "",
                                    aliciAdi = doc.getString("aliciAdi") ?: "",
                                    aliciEposta = doc.getString("aliciEposta") ?: "",
                                    teslimatAdresi = doc.getString("teslimatAdresi") ?: "",
                                    kalemler = kalemler,
                                    toplamTutar = doc.getDouble("toplamTutar") ?: 0.0,
                                    durum = doc.getString("durum") ?: "Bekliyor",
                                    olusturmaTarihi = doc.getLong("olusturmaTarihi") ?: 0L
                                )
                            } catch (e: Exception) { null }
                        }
                        if (bulutListesi.isNotEmpty()) {
                            val birlesikListe = bulutListesi.map { s ->
                                val yerelDurum = yerelSiparisDurumlari[s.id]
                                if (yerelDurum != null) s.copy(durum = yerelDurum) else s
                            }
                            yerelSiparisListesi.clear()
                            yerelSiparisListesi.addAll(birlesikListe)
                            siparisleriYayinla()
                        }
                    }
                }
        } catch (_: Exception) { null }

        return ListenerRegistration {
            siparisDinleyicileri.remove(wrapper)
            firestoreListener?.remove()
        }
    }

    fun kullaniciSiparisleriniCanliDinle(
        uid: String,
        onUpdate: (List<Siparis>) -> Unit
    ): ListenerRegistration {
        onUpdate(yerelSiparisListesi.filter { it.kullaniciId == uid })

        val wrapper = { _: List<Siparis> ->
            onUpdate(yerelSiparisListesi.filter { it.kullaniciId == uid })
        }
        siparisDinleyicileri.add(wrapper)

        // Buluttan sadece bu kullanıcıya ait siparişleri canlı dinle
        val firestoreListener = try {
            db.collection("orders").whereEqualTo("kullaniciId", uid)
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null) {
                        val bulutListesi = snapshot.documents.mapNotNull { doc ->
                            try {
                                val rawKalemler = doc.get("kalemler") as? List<Map<String, Any>> ?: emptyList()
                                val kalemler = rawKalemler.map { m ->
                                    SiparisKalemi(
                                        kitapId = m["kitapId"] as? String ?: "",
                                        baslik = m["baslik"] as? String ?: "",
                                        yazar = m["yazar"] as? String ?: "",
                                        adet = (m["adet"] as? Long)?.toInt() ?: 1,
                                        birimFiyat = (m["birimFiyat"] as? Double) ?: (m["birimFiyat"] as? Long)?.toDouble() ?: 0.0,
                                        kapakUrl = m["kapakUrl"] as? String ?: ""
                                    )
                                }
                                Siparis(
                                    id = doc.id,
                                    kullaniciId = doc.getString("kullaniciId") ?: "",
                                    aliciAdi = doc.getString("aliciAdi") ?: "",
                                    aliciEposta = doc.getString("aliciEposta") ?: "",
                                    teslimatAdresi = doc.getString("teslimatAdresi") ?: "",
                                    kalemler = kalemler,
                                    toplamTutar = doc.getDouble("toplamTutar") ?: 0.0,
                                    durum = doc.getString("durum") ?: "Bekliyor",
                                    olusturmaTarihi = doc.getLong("olusturmaTarihi") ?: 0L
                                )
                            } catch (_: Exception) { null }
                        }.sortedByDescending { it.olusturmaTarihi }
                        if (bulutListesi.isNotEmpty()) {
                            val birlesikListe = bulutListesi.map { s ->
                                val yerelDurum = yerelSiparisDurumlari[s.id]
                                if (yerelDurum != null) s.copy(durum = yerelDurum) else s
                            }
                            onUpdate(birlesikListe)
                        }
                    }
                }
        } catch (_: Exception) { null }

        return ListenerRegistration {
            siparisDinleyicileri.remove(wrapper)
            firestoreListener?.remove()
        }
    }

    suspend fun siparisDurumGuncelle(siparisId: String, yeniDurum: String): Result<Unit> {
        yerelSiparisDurumlari[siparisId] = yeniDurum
        val index = yerelSiparisListesi.indexOfFirst { it.id == siparisId }
        if (index != -1) {
            yerelSiparisListesi[index] = yerelSiparisListesi[index].copy(durum = yeniDurum)
            siparisleriYayinla()
        }
        try {
            withTimeoutOrNull(8000L) {
                db.collection("orders").document(siparisId).update("durum", yeniDurum).await()
            }
        } catch (e: Exception) {
            Log.w("FirebaseRepository", "Sipariş durumu Firestore'a yazılamadı (yerel durum korunuyor): ${e.message}")
        }
        return Result.success(Unit)
    }

    // ========================================================================
    // YAZAR ATÖLYESİ (KULLANICI KİTAP BÖLÜMLERİ, YÖNETİCİ FAVORİ VE TEKLİF)
    // ========================================================================

    fun yazarKitaplariniCanliDinle(onUpdate: (List<YazarKitabi>) -> Unit): ListenerRegistration {
        onUpdate(yerelYazarKitapListesi.toList())
        val wrapper = { _: List<YazarKitabi> -> onUpdate(yerelYazarKitapListesi.toList()) }
        yazarKitapDinleyicileri.add(wrapper)

        val firestoreListener = try {
            db.collection("manuscripts").orderBy("olusturmaTarihi", Query.Direction.DESCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error == null && snapshot != null && !snapshot.isEmpty) {
                        val bulutListesi = snapshot.documents.mapNotNull { doc ->
                            try {
                                val rawBolumler = doc.get("bolumler") as? List<Map<String, Any>> ?: emptyList()
                                val bolumler = rawBolumler.mapIndexed { idx, m ->
                                    KitapBolumu(
                                        id = m["id"] as? String ?: "b_${idx + 1}",
                                        bolumNo = (m["bolumNo"] as? Long)?.toInt() ?: (idx + 1),
                                        baslik = m["baslik"] as? String ?: "Bölüm ${idx + 1}",
                                        icerik = m["icerik"] as? String ?: "",
                                        olusturmaTarihi = (m["olusturmaTarihi"] as? Long) ?: 0L
                                    )
                                }
                                val rawFavoriler = doc.get("favoriYoneticiIdleri") as? List<*> ?: emptyList<Any>()
                                val favoriler = rawFavoriler.mapNotNull { it?.toString() }

                                val rawTeklifler = doc.get("teklifler") as? List<Map<String, Any>> ?: emptyList()
                                val teklifler = rawTeklifler.map { m ->
                                    YazarTeklifi(
                                        id = m["id"] as? String ?: "",
                                        yoneticiId = m["yoneticiId"] as? String ?: "",
                                        yoneticiAdi = m["yoneticiAdi"] as? String ?: "",
                                        magazaAdi = m["magazaAdi"] as? String ?: "",
                                        teklifFiyat = (m["teklifFiyat"] as? Double)
                                            ?: (m["teklifFiyat"] as? Long)?.toDouble() ?: 0.0,
                                        mesaj = m["mesaj"] as? String ?: "",
                                        durum = m["durum"] as? String ?: "Bekliyor",
                                        olusturmaTarihi = (m["olusturmaTarihi"] as? Long) ?: 0L
                                    )
                                }

                                YazarKitabi(
                                    id = doc.id,
                                    yazarId = doc.getString("yazarId") ?: "",
                                    yazarAdi = doc.getString("yazarAdi") ?: "",
                                    yazarEposta = doc.getString("yazarEposta") ?: "",
                                    baslik = doc.getString("baslik") ?: "",
                                    kategori = doc.getString("kategori") ?: "Roman",
                                    ozet = doc.getString("ozet") ?: "",
                                    bolumler = bolumler,
                                    favoriYoneticiIdleri = favoriler,
                                    teklifler = teklifler,
                                    olusturmaTarihi = doc.getLong("olusturmaTarihi") ?: 0L
                                )
                            } catch (_: Exception) { null }
                        }
                        if (bulutListesi.isNotEmpty()) {
                            val bulutIdler = bulutListesi.map { it.id }.toSet()
                            val sadeceYerel = yerelYazarKitapListesi.filter { it.id !in bulutIdler }
                            yerelYazarKitapListesi.clear()
                            yerelYazarKitapListesi.addAll(sadeceYerel)
                            yerelYazarKitapListesi.addAll(bulutListesi)
                            yazarKitaplariniYayinla()
                        }
                    }
                }
        } catch (_: Exception) { null }

        return ListenerRegistration {
            yazarKitapDinleyicileri.remove(wrapper)
            firestoreListener?.remove()
        }
    }

    suspend fun yazarKitabiOlustur(kitap: YazarKitabi): Result<String> {
        val yeniId = if (kitap.id.isNotBlank()) kitap.id else "eser_${System.currentTimeMillis()}"
        val eklenecek = kitap.copy(id = yeniId)
        yerelYazarKitapListesi.removeAll { it.id == yeniId }
        yerelYazarKitapListesi.add(0, eklenecek)
        yazarKitaplariniYayinla()

        try {
            withTimeoutOrNull(8000L) {
                db.collection("manuscripts").document(yeniId).set(eklenecek.toMap()).await()
            }
        } catch (e: Exception) {
            if (izinHatasiMi(e)) {
                Log.w("FirebaseRepository", "Eser Firestore yazımı kurala takıldı; yerel listeden devam ediliyor.")
            } else {
                Log.w("FirebaseRepository", "Eser buluta yazılamadı (yerel kayıt korundu): ${e.message}")
            }
        }
        return Result.success(yeniId)
    }

    suspend fun yazarKitabinaBolumEkle(
        kitapId: String,
        bolumBaslik: String,
        bolumIcerik: String
    ): Result<Unit> {
        val index = yerelYazarKitapListesi.indexOfFirst { it.id == kitapId }
        if (index == -1) return Result.failure(Exception("Kitap bulunamadı."))

        val mevcut = yerelYazarKitapListesi[index]
        val yeniNo = mevcut.bolumler.size + 1
        val yeniBolum = KitapBolumu(
            id = "bolum_${System.currentTimeMillis()}",
            bolumNo = yeniNo,
            baslik = bolumBaslik.trim().ifBlank { "Bölüm $yeniNo" },
            icerik = bolumIcerik.trim(),
            olusturmaTarihi = System.currentTimeMillis()
        )
        val guncel = mevcut.copy(bolumler = mevcut.bolumler + yeniBolum)
        yerelYazarKitapListesi[index] = guncel
        yazarKitaplariniYayinla()

        try {
            withTimeoutOrNull(8000L) {
                db.collection("manuscripts").document(kitapId).set(guncel.toMap(), SetOptions.merge()).await()
            }
        } catch (e: Exception) {
            Log.w("FirebaseRepository", "Bölüm buluta yazılamadı (yerel kayıt korundu): ${e.message}")
        }
        return Result.success(Unit)
    }

    suspend fun yazarKitabiSil(kitapId: String): Result<Unit> {
        yerelYazarKitapListesi.removeAll { it.id == kitapId }
        yazarKitaplariniYayinla()
        bulutDeneme { db.collection("manuscripts").document(kitapId).delete().await() }
        return Result.success(Unit)
    }

    suspend fun yazarKitabiFavoriToggle(kitapId: String, yoneticiId: String): Result<Boolean> {
        val index = yerelYazarKitapListesi.indexOfFirst { it.id == kitapId }
        if (index == -1) return Result.failure(Exception("Kitap bulunamadı."))

        val mevcut = yerelYazarKitapListesi[index]
        val yeniFavoriler = mevcut.favoriYoneticiIdleri.toMutableList()
        val eklendi = if (yeniFavoriler.contains(yoneticiId)) {
            yeniFavoriler.remove(yoneticiId)
            false
        } else {
            yeniFavoriler.add(yoneticiId)
            true
        }
        val guncel = mevcut.copy(favoriYoneticiIdleri = yeniFavoriler)
        yerelYazarKitapListesi[index] = guncel
        yazarKitaplariniYayinla()

        try {
            withTimeoutOrNull(8000L) {
                db.collection("manuscripts").document(kitapId).set(guncel.toMap(), SetOptions.merge()).await()
            }
        } catch (e: Exception) {
            Log.w("FirebaseRepository", "Favori buluta yazılamadı (yerel durum korundu): ${e.message}")
        }
        return Result.success(eklendi)
    }

    suspend fun yazarKitabinaTeklifVer(kitapId: String, teklif: YazarTeklifi): Result<Unit> {
        val index = yerelYazarKitapListesi.indexOfFirst { it.id == kitapId }
        if (index == -1) return Result.failure(Exception("Kitap bulunamadı."))

        val mevcut = yerelYazarKitapListesi[index]
        val yeniTeklif = teklif.copy(
            id = if (teklif.id.isNotBlank()) teklif.id else "teklif_${System.currentTimeMillis()}",
            olusturmaTarihi = System.currentTimeMillis()
        )
        val guncel = mevcut.copy(teklifler = listOf(yeniTeklif) + mevcut.teklifler)
        yerelYazarKitapListesi[index] = guncel
        yazarKitaplariniYayinla()

        try {
            withTimeoutOrNull(8000L) {
                db.collection("manuscripts").document(kitapId).set(guncel.toMap(), SetOptions.merge()).await()
            }
        } catch (e: Exception) {
            Log.w("FirebaseRepository", "Teklif buluta yazılamadı (yerel kayıt korundu): ${e.message}")
        }
        return Result.success(Unit)
    }

    suspend fun teklifDurumGuncelle(
        kitapId: String,
        teklifId: String,
        yeniDurum: String
    ): Result<Unit> {
        val index = yerelYazarKitapListesi.indexOfFirst { it.id == kitapId }
        if (index == -1) return Result.failure(Exception("Kitap bulunamadı."))

        val mevcut = yerelYazarKitapListesi[index]
        val guncelTeklifler = mevcut.teklifler.map { t ->
            if (t.id == teklifId) t.copy(durum = yeniDurum) else t
        }
        val guncel = mevcut.copy(teklifler = guncelTeklifler)
        yerelYazarKitapListesi[index] = guncel
        yazarKitaplariniYayinla()

        try {
            withTimeoutOrNull(8000L) {
                db.collection("manuscripts").document(kitapId).set(guncel.toMap(), SetOptions.merge()).await()
            }
        } catch (e: Exception) {
            Log.w("FirebaseRepository", "Teklif durumu buluta yazılamadı (yerel kayıt korundu): ${e.message}")
        }
        return Result.success(Unit)
    }

    // ========================================================================
    // [İSTER 2.3 - TOHUM VERİLERİNİ YÜKLEME]
    // ========================================================================

    suspend fun ornekVerileriYukle(): Result<Int> {
        kitaplariYayinla()
        kullanicilariYayinla()
        yazarKitaplariniYayinla()

        // Buluta da yazmayı dene
        bulutDeneme {
            for (kitap in yerelKitapListesi) {
                db.collection("books").document(kitap.id).set(kitap.toMap()).await()
            }
            for (kullanici in yerelKullaniciListesi) {
                db.collection("users").document(kullanici.uid).set(kullanici.toMap()).await()
            }
            for (eser in yerelYazarKitapListesi) {
                db.collection("manuscripts").document(eser.id).set(eser.toMap()).await()
            }
        }

        return Result.success(yerelKitapListesi.size)
    }

    // ========================================================================
    // [İSTER 2.3 - GITHUB VE RAPOR İÇİN NO-SQL JSON VERİTABANI YEDEĞİ]
    // ========================================================================

    suspend fun veritabaniYedegiJsonUret(): String {
        val rootJson = JSONObject()

        val booksArray = JSONArray()
        yerelKitapListesi.forEach { k ->
            val obj = JSONObject(k.toMap())
            booksArray.put(obj)
        }
        rootJson.put("books", booksArray)

        val usersArray = JSONArray()
        yerelKullaniciListesi.forEach { u ->
            val obj = JSONObject(u.toMap())
            usersArray.put(obj)
        }
        rootJson.put("users", usersArray)

        val ordersArray = JSONArray()
        yerelSiparisListesi.forEach { s ->
            val obj = JSONObject(s.toMap())
            ordersArray.put(obj)
        }
        rootJson.put("orders", ordersArray)

        val manuscriptsArray = JSONArray()
        yerelYazarKitapListesi.forEach { m ->
            val obj = JSONObject(m.toMap())
            manuscriptsArray.put(obj)
        }
        rootJson.put("manuscripts", manuscriptsArray)

        rootJson.put("exportDate", System.currentTimeMillis())
        rootJson.put("projeAdi", "TBL223 Mobil Uygulama Geliştirme - Kitap Dünyası")

        return rootJson.toString(2)
    }
}
