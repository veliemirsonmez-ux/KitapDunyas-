package com.example.proje1.data

import android.content.Context

/**
 * Merkezi Oturum ve "Beni Hatırla" Yöneticisi.
 *
 * Neden ayrı bir yönetici sınıf?
 * - Çıkış (Logout) işlemi hem Profil ekranından hem de Yönetici üst barından yapılabilir.
 * - Tüm yerel tercihleri (SharedPreferences), Firebase oturumunu ve bellek içi AppState verilerini
 *   tek bir yerden sıfırlayarak bir hesaptan çıkıp diğerine girildiğinde eski rol kalıntısı kalmasını engeller.
 * - Güvenlik gereği şifre asla cihazda düz metin olarak saklanmaz; otomatik giriş yalnızca
 *   Firebase Authentication'ın kalıcı oturumu ve 'beni_hatirla' bayrağı birlikte aktifse yapılır.
 */
object SessionManager {

    private const val PREFS_ADI = "kitap_dunyasi_prefs"
    private const val KEY_BENI_HATIRLA = "beni_hatirla"
    private const val KEY_SON_MOD_ADMIN = "son_mod_admin"
    private const val KEY_EPOSTA_USER = "hatirla_eposta_user"
    private const val KEY_EPOSTA_ADMIN = "hatirla_eposta_admin"
    private const val KEY_ROL_YEDEK_PREFIX = "rol_yedek_"
    private const val KEY_OKUMA_HEDEFI_PREFIX = "okuma_hedefi_"
    private const val KEY_OKUNAN_KITAP_PREFIX = "okunan_kitap_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_ADI, Context.MODE_PRIVATE)

    /**
     * Yeni kayıt sırasında belirlenen rolü cihazda yedekler.
     * Ana kaynak her zaman Firestore 'users/{uid}' belgesidir; bu yedek yalnızca
     * bulut belgesi henüz oluşmamışsa veya çevrimdışı kurtarma gerektiğinde kullanılır.
     */
    fun rolYedegiKaydet(context: Context, eposta: String, role: String) {
        val anahtar = KEY_ROL_YEDEK_PREFIX + eposta.trim().lowercase()
        prefs(context).edit().putString(anahtar, role.trim().lowercase()).apply()
    }

    fun rolYedegiOku(context: Context, eposta: String): String? {
        val anahtar = KEY_ROL_YEDEK_PREFIX + eposta.trim().lowercase()
        return prefs(context).getString(anahtar, null)
    }

    fun beniHatirlaAktifMi(context: Context): Boolean =
        prefs(context).getBoolean(KEY_BENI_HATIRLA, false)

    fun sonModAdminMi(context: Context): Boolean =
        prefs(context).getBoolean(KEY_SON_MOD_ADMIN, false)

    fun hatirlananEposta(context: Context, adminModu: Boolean): String {
        val anahtar = if (adminModu) KEY_EPOSTA_ADMIN else KEY_EPOSTA_USER
        return prefs(context).getString(anahtar, "").orEmpty()
    }

    /**
     * Başarılı giriş sonrasında kullanıcının "Beni Hatırla" tercihini ve ilgili rolün e-postasını kaydeder.
     */
    fun girisTercihiniKaydet(
        context: Context,
        beniHatirla: Boolean,
        adminModu: Boolean,
        eposta: String
    ) {
        val editor = prefs(context).edit()
        editor.putBoolean(KEY_BENI_HATIRLA, beniHatirla)
        editor.putBoolean(KEY_SON_MOD_ADMIN, adminModu)
        val epostaAnahtari = if (adminModu) KEY_EPOSTA_ADMIN else KEY_EPOSTA_USER
        if (beniHatirla) {
            editor.putString(epostaAnahtari, eposta.trim())
        } else {
            editor.remove(epostaAnahtari)
        }
        editor.apply()
    }

    /**
     * Tam ve güvenli çıkış:
     * 1. "Beni Hatırla" bayrağını kapatır (tekrar açılışta otomatik girişi önler),
     * 2. Firebase Auth oturumunu ve Repository bellek oturumunu temizler,
     * 3. AppState içindeki aktif kullanıcı, sepet ve favorileri sıfırlar.
     */
    fun tamCikisYap(context: Context) {
        prefs(context).edit()
            .putBoolean(KEY_BENI_HATIRLA, false)
            .apply()
        FirebaseRepository.cikisYap()
        AppState.oturumuTemizle()
    }

    /** Kullanıcı bazlı yıllık okuma hedefini (varsayılan 12 kitap) okur. */
    fun okumaHedefiOku(context: Context, uid: String): Int =
        prefs(context).getInt(KEY_OKUMA_HEDEFI_PREFIX + uid, 12).coerceAtLeast(1)

    fun okumaHedefiKaydet(context: Context, uid: String, hedef: Int) {
        prefs(context).edit()
            .putInt(KEY_OKUMA_HEDEFI_PREFIX + uid, hedef.coerceAtLeast(1))
            .apply()
    }

    /** Kullanıcının bitirdiği kitap sayısını (demo başlangıcı: 3) okur. */
    fun okunanKitapOku(context: Context, uid: String): Int =
        prefs(context).getInt(KEY_OKUNAN_KITAP_PREFIX + uid, 3).coerceAtLeast(0)

    fun okunanKitapKaydet(context: Context, uid: String, adet: Int) {
        prefs(context).edit()
            .putInt(KEY_OKUNAN_KITAP_PREFIX + uid, adet.coerceAtLeast(0))
            .apply()
    }
}
