package com.example.proje1.model

// ============================================================================
// [İSTER 2.3 - NoSQL Veri Modelleri]
// Bu dosya Firestore NoSQL veritabanında saklanan koleksiyonların veri modellerini içerir.
// ============================================================================

/**
 * [İSTER 2.2.1 & 2.2.2] Kitap (Ürün) Modeli
 * Firestore 'books' koleksiyonunda bir dokümana karşılık gelir.
 */
data class Kitap(
    val id: String = "",
    val baslik: String = "",
    val yazar: String = "",
    val fiyat: Double = 0.0,
    val stok: Int = 0,
    val aciklama: String = "",
    val saticiAdi: String = "Emir Kitabevi",
    val saticiKonumu: String = "",
    val kategori: String = "Genel",
    val kapakUrl: String = "",
    val satistaMi: Boolean = true,
    val isbn: String = "",
    val sayfaSayisi: Int = 0
) {
    // Firestore NoSQL için Map dönüşümü
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "baslik" to baslik,
        "yazar" to yazar,
        "fiyat" to fiyat,
        "stok" to stok,
        "aciklama" to aciklama,
        "saticiAdi" to saticiAdi,
        "saticiKonumu" to saticiKonumu,
        "kategori" to kategori,
        "kapakUrl" to kapakUrl,
        "satistaMi" to satistaMi,
        "isbn" to isbn,
        "sayfaSayisi" to sayfaSayisi
    )
}

/**
 * Uygulama genelindeki kesin kullanıcı rolleri.
 * Firestore 'users' koleksiyonundaki 'role' alanı ("admin" / "user") tek doğruluk kaynağıdır.
 */
enum class KullaniciRolu {
    ADMIN,
    USER;

    companion object {
        /**
         * Veritabanından gelen string rol değerini tip güvenli enum'a çevirir.
         * Bilinmeyen veya boş değerler güvenlik gereği her zaman USER kabul edilir.
         */
        fun fromString(deger: String?): KullaniciRolu =
            if (deger?.trim()?.equals("admin", ignoreCase = true) == true) ADMIN else USER
    }
}

/**
 * [İSTER 2.1 & 2.2] Kullanıcı Modeli (Admin ve User Rolleri)
 * Firestore 'users' koleksiyonunda saklanır.
 */
data class Kullanici(
    val uid: String = "",
    val adSoyad: String = "",
    val eposta: String = "",
    val role: String = "user", // "admin" veya "user"
    val aktifMi: Boolean = true, // [İSTER 2.1] Üyelik Dondurma/Pasifleştirme
    val kayitTarihi: Long = System.currentTimeMillis(),
    val magazaAdi: String = "", // Yöneticinin satış evi / kitabevi adı
    val magazaKonumu: String = "" // Yöneticinin satış evi konumu / adresi
) {
    /** Tip güvenli rol bilgisi — tüm ekranlar yetki kararını bu özellik üzerinden verir. */
    val kullaniciRolu: KullaniciRolu
        get() = KullaniciRolu.fromString(role)

    /** Kullanıcının yönetici (satıcı) rolüne sahip olup olmadığını döner. */
    val yoneticiMi: Boolean
        get() = kullaniciRolu == KullaniciRolu.ADMIN

    fun toMap(): Map<String, Any?> = mapOf(
        "uid" to uid,
        "adSoyad" to adSoyad,
        "eposta" to eposta,
        "role" to if (yoneticiMi) "admin" else "user",
        "aktifMi" to aktifMi,
        "kayitTarihi" to kayitTarihi,
        "magazaAdi" to magazaAdi,
        "magazaKonumu" to magazaKonumu
    )
}

/**
 * [İSTER 2.2.1 & 2.2.2] Sipariş Kalemi Modeli
 */
data class SiparisKalemi(
    val kitapId: String = "",
    val baslik: String = "",
    val yazar: String = "",
    val adet: Int = 1,
    val birimFiyat: Double = 0.0,
    val kapakUrl: String = ""
)

/**
 * [İSTER 2.2.1 & 2.2.2] Sipariş Modeli
 * Firestore 'orders' koleksiyonunda saklanır.
 */
data class Siparis(
    val id: String = "",
    val kullaniciId: String = "",
    val aliciAdi: String = "",
    val aliciEposta: String = "",
    val teslimatAdresi: String = "",
    val kalemler: List<SiparisKalemi> = emptyList(),
    val toplamTutar: Double = 0.0,
    val durum: String = "Bekliyor", // "Bekliyor", "Onaylandı", "Kargoya Verildi", "Teslim Edildi"
    val olusturmaTarihi: Long = System.currentTimeMillis()
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "kullaniciId" to kullaniciId,
        "aliciAdi" to aliciAdi,
        "aliciEposta" to aliciEposta,
        "teslimatAdresi" to teslimatAdresi,
        "kalemler" to kalemler.map {
            mapOf(
                "kitapId" to it.kitapId,
                "baslik" to it.baslik,
                "yazar" to it.yazar,
                "adet" to it.adet,
                "birimFiyat" to it.birimFiyat,
                "kapakUrl" to it.kapakUrl
            )
        },
        "toplamTutar" to toplamTutar,
        "durum" to durum,
        "olusturmaTarihi" to olusturmaTarihi
    )
}

/**
 * [İSTER 2.3 - Web API 1] Google Books API'den dönen kitap nesnesi
 */
data class GoogleKitap(
    val id: String,
    val baslik: String,
    val yazarlar: String,
    val aciklama: String,
    val sayfaSayisi: Int,
    val kapakUrl: String,
    val yayinTarihi: String,
    val isbn: String
)

/**
 * [İSTER 2.3 - Web API 2] Döviz Kuru Modeli (TRY bazlı kurlar)
 */
data class DovizKurlari(
    val usdKuru: Double = 0.029, // 1 TRY ~ USD
    val eurKuru: Double = 0.027  // 1 TRY ~ EUR
)

/**
 * Kullanıcının kendi yazdığı kitabın tek bir bölümü.
 */
data class KitapBolumu(
    val id: String = "",
    val bolumNo: Int = 1,
    val baslik: String = "",
    val icerik: String = "",
    val olusturmaTarihi: Long = System.currentTimeMillis()
)

/**
 * Yöneticinin (yayıncı/kitabevi) kullanıcı kitabına sunduğu "Kitaba Talibim" fiyat teklifi.
 */
data class YazarTeklifi(
    val id: String = "",
    val yoneticiId: String = "",
    val yoneticiAdi: String = "",
    val magazaAdi: String = "",
    val teklifFiyat: Double = 0.0,
    val mesaj: String = "",
    val durum: String = "Bekliyor", // "Bekliyor", "Kabul Edildi", "Reddedildi"
    val olusturmaTarihi: Long = System.currentTimeMillis()
)

/**
 * Kullanıcıların kendi kitap bölümlerini yazdığı ve yöneticilerin okuyup
 * favorileyerek fiyat teklifi ("Kitaba Talibim") sunabildiği eser modeli.
 * Firestore 'manuscripts' koleksiyonunda saklanır.
 */
data class YazarKitabi(
    val id: String = "",
    val yazarId: String = "",
    val yazarAdi: String = "",
    val yazarEposta: String = "",
    val baslik: String = "",
    val kategori: String = "Roman",
    val ozet: String = "",
    val bolumler: List<KitapBolumu> = emptyList(),
    val favoriYoneticiIdleri: List<String> = emptyList(),
    val teklifler: List<YazarTeklifi> = emptyList(),
    val olusturmaTarihi: Long = System.currentTimeMillis()
) {
    fun toMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "yazarId" to yazarId,
        "yazarAdi" to yazarAdi,
        "yazarEposta" to yazarEposta,
        "baslik" to baslik,
        "kategori" to kategori,
        "ozet" to ozet,
        "bolumler" to bolumler.map {
            mapOf(
                "id" to it.id,
                "bolumNo" to it.bolumNo,
                "baslik" to it.baslik,
                "icerik" to it.icerik,
                "olusturmaTarihi" to it.olusturmaTarihi
            )
        },
        "favoriYoneticiIdleri" to favoriYoneticiIdleri,
        "teklifler" to teklifler.map {
            mapOf(
                "id" to it.id,
                "yoneticiId" to it.yoneticiId,
                "yoneticiAdi" to it.yoneticiAdi,
                "magazaAdi" to it.magazaAdi,
                "teklifFiyat" to it.teklifFiyat,
                "mesaj" to it.mesaj,
                "durum" to it.durum,
                "olusturmaTarihi" to it.olusturmaTarihi
            )
        },
        "olusturmaTarihi" to olusturmaTarihi
    )
}
