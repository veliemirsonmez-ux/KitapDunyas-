package com.example.proje1.data

import com.example.proje1.model.DovizKurlari
import com.example.proje1.model.Kitap
import com.example.proje1.model.Kullanici
import com.example.proje1.model.SiparisKalemi

/**
 * Uygulama genelinde ekranlar arasında paylaşılan merkezi bellek içi durum (Single In-Memory State).
 * Çıkış yapıldığında SessionManager.tamCikisYap() tarafından tamamen sıfırlanır.
 */
object AppState {
    var aktifKullanici: Kullanici? = null
    var dovizKurlari: DovizKurlari = DovizKurlari()
    var tumKitaplar: List<Kitap> = emptyList()

    /** Aktif oturumun yönetici (ADMIN) rolünde olup olmadığını döner. */
    val yoneticiMi: Boolean
        get() = aktifKullanici?.yoneticiMi == true

    // Sepetteki ürünler (yalnızca USER rolü tarafından kullanılır)
    val sepet: MutableList<SiparisKalemi> = mutableListOf()

    // Kullanıcının Favori / Okuma Listesi kitap kimlikleri
    val favoriKitapIdleri: MutableSet<String> = mutableSetOf()

    fun favoriMi(kitapId: String): Boolean = favoriKitapIdleri.contains(kitapId)

    fun favoriToggle(kitapId: String): Boolean {
        return if (favoriKitapIdleri.contains(kitapId)) {
            favoriKitapIdleri.remove(kitapId)
            false
        } else {
            favoriKitapIdleri.add(kitapId)
            true
        }
    }

    /**
     * Stok ve yetki doğrulamalı sepete ekleme.
     *
     * Neden Result<Int> döner?
     * - Stokta 0 olan veya satış dışı kitapların eklenmesini engeller.
     * - Sepetteki mevcut adet + eklenmek istenen adet toplamının mevcut stoğu aşmasını önler.
     * - Yönetici rolünün yanlışlıkla sepete ürün eklemesini engeller.
     * - Başarı durumunda gerçekte eklenen adet sayısını döner.
     */
    fun sepeteEkle(kitap: Kitap, adet: Int = 1): Result<Int> {
        if (yoneticiMi) {
            return Result.failure(Exception("Yönetici hesapları sepete ürün ekleyemez."))
        }
        if (!kitap.satistaMi || kitap.stok <= 0) {
            return Result.failure(Exception("Bu kitap şu an satışta değil veya tükendi."))
        }
        if (adet <= 0 || kitap.fiyat <= 0.0) {
            return Result.failure(Exception("Geçersiz adet veya fiyat bilgisi."))
        }

        val mevcut = sepet.find { it.kitapId == kitap.id }
        val sepettekiMevcutAdet = mevcut?.adet ?: 0
        val eklenebilirKalan = kitap.stok - sepettekiMevcutAdet

        if (eklenebilirKalan <= 0) {
            return Result.failure(Exception("Bu kitap için mevcut stok sınırına (${kitap.stok} adet) ulaştınız."))
        }

        val gercekEklenen = adet.coerceAtMost(eklenebilirKalan)
        if (mevcut != null) {
            val idx = sepet.indexOf(mevcut)
            sepet[idx] = mevcut.copy(adet = sepettekiMevcutAdet + gercekEklenen)
        } else {
            sepet.add(
                SiparisKalemi(
                    kitapId = kitap.id,
                    baslik = kitap.baslik,
                    yazar = kitap.yazar,
                    adet = gercekEklenen,
                    birimFiyat = kitap.fiyat,
                    kapakUrl = kitap.kapakUrl
                )
            )
        }
        return Result.success(gercekEklenen)
    }

    fun sepetToplamAdet(): Int = sepet.sumOf { it.adet }
    fun sepetToplamTutar(): Double = sepet.sumOf { it.birimFiyat * it.adet }

    /**
     * Çıkış veya hesap değişikliği sırasında eski kullanıcıya ait tüm bellek içi state'leri temizler.
     */
    fun oturumuTemizle() {
        aktifKullanici = null
        sepet.clear()
        favoriKitapIdleri.clear()
    }
}
