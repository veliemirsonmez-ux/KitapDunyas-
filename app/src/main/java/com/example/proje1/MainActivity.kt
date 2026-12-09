package com.example.proje1

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.View
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.proje1.data.ApiServices
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.data.SessionManager
import com.example.proje1.databinding.ActivityMainBinding
import com.example.proje1.sensor.ShakeDetector
import com.example.proje1.ui.AdminFragment
import com.example.proje1.ui.CartFragment
import com.example.proje1.ui.CatalogFragment
import com.example.proje1.ui.ExploreFragment
import com.example.proje1.ui.OrdersFragment
import com.example.proje1.ui.ProfileFragment
import com.example.proje1.ui.WriterFragment
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * [İSTER 2.2 & 2.3] Ana Uygulama Çerçevesi
 * Alt menü (BottomNavigationView), Rol Bazlı Admin Paneli, Canlı Döviz Kuru,
 * Firestore Kitap Dinleyicisi ve İvmeölçer (ShakeDetector) sensörünü yönetir.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private var kitapDinleyici: ListenerRegistration? = null
    private var shakeDetector: ShakeDetector? = null
    private var sansliKitapDialog: AlertDialog? = null
    private var adminModu: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Oturum kontrolü: Giriş yapılmamışsa LoginActivity'ye yönlendir
        if (AppState.aktifKullanici == null) {
            startActivity(Intent(this, LoginActivity::class.java))
            finish()
            return
        }

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adminModu = AppState.yoneticiMi

        if (adminModu) {
            // [YÖNETİCİ PANELİ] Tamamen ayrı yönetici kabuğu ve alt menüsü
            binding.toolbar.setBackgroundColor(ContextCompat.getColor(this, R.color.primary_dark))
            binding.btnAdmin.visibility = View.VISIBLE
            binding.btnAdmin.text = "Çıkış"
            binding.btnAdmin.setOnClickListener {
                SessionManager.tamCikisYap(this)
                val intent = Intent(this, LoginActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            }

            binding.bottomNav.menu.clear()
            binding.bottomNav.inflateMenu(R.menu.admin_bottom_nav_menu)
            binding.bottomNav.setOnItemSelectedListener { item ->
                when (item.itemId) {
                    R.id.nav_admin_panel -> {
                        ekranDegistir(AdminFragment(), "Yönetici Paneli")
                        true
                    }
                    R.id.nav_admin_eserler -> {
                        ekranDegistir(WriterFragment(), "Yazar Eserleri & Teklifler")
                        true
                    }
                    R.id.nav_admin_kesif -> {
                        ekranDegistir(ExploreFragment(), "Kitap Aktar (API)")
                        true
                    }
                    R.id.nav_admin_profil -> {
                        ekranDegistir(ProfileFragment(), "Yönetici Profili")
                        true
                    }
                    else -> false
                }
            }

            if (savedInstanceState == null) {
                ekranDegistir(AdminFragment(), "Yönetici Paneli")
            }
        } else {
            // [KULLANICI PANELİ] Müşteri kataloğu, sepet, siparişler, profil ve Yazar Atölyesi
            binding.btnAdmin.visibility = View.VISIBLE
            binding.btnAdmin.text = "Kitabımı Yaz"
            binding.btnAdmin.setOnClickListener {
                yazarAtolyesiniAc(WriterFragment.SEKME_KENDI_KITAPLARIM)
            }

            val kullaniciSekmeAc: (Int) -> Boolean = { itemId ->
                when (itemId) {
                    R.id.nav_katalog -> {
                        ekranDegistir(CatalogFragment(), "Kitap Dünyası")
                        true
                    }
                    R.id.nav_kesif -> {
                        ekranDegistir(ExploreFragment(), "Kitap Keşfet")
                        true
                    }
                    R.id.nav_sepet -> {
                        ekranDegistir(CartFragment(), "Sepetim")
                        true
                    }
                    R.id.nav_siparisler -> {
                        ekranDegistir(OrdersFragment(), "Siparişlerim")
                        true
                    }
                    R.id.nav_profil -> {
                        ekranDegistir(ProfileFragment(), "Profilim")
                        true
                    }
                    else -> false
                }
            }
            binding.bottomNav.setOnItemSelectedListener { item -> kullaniciSekmeAc(item.itemId) }
            binding.bottomNav.setOnItemReselectedListener { item -> kullaniciSekmeAc(item.itemId) }

            if (savedInstanceState == null) {
                ekranDegistir(CatalogFragment(), "Kitap Dünyası")
            }

            // [İSTER 2.3 - Sensör] Telefon sallandığında rastgele şanslı kitap öner (Kullanıcı modu)
            shakeDetector = ShakeDetector(this) {
                runOnUiThread {
                    sansliKitapOner()
                }
            }
            sepetRozetiniGuncelle()
        }

        // [İSTER 2.3 - Web API 2] Canlı döviz kurlarını ve kullanıcının favori kitaplarını yükle
        lifecycleScope.launch {
            AppState.dovizKurlari = ApiServices.guncelKurlariGetir()
            val bulutFavoriler = FirebaseRepository.favorileriYukle()
            if (bulutFavoriler.isNotEmpty()) {
                AppState.favoriKitapIdleri.addAll(bulutFavoriler)
            }
        }

        // [İSTER 2.3 - Firestore] Kitap listesini gerçek zamanlı dinle
        kitapDinleyici = FirebaseRepository.kitaplariCanliDinle(false) { kitaplar ->
            AppState.tumKitaplar = kitaplar
        }
    }

    override fun onResume() {
        super.onResume()
        shakeDetector?.baslat()
        sepetRozetiniGuncelle()
    }

    override fun onPause() {
        super.onPause()
        shakeDetector?.durdur()
    }

    override fun onDestroy() {
        kitapDinleyici?.remove()
        sansliKitapDialog?.dismiss()
        super.onDestroy()
    }

    /**
     * Alt menüdeki Sepet simgesinin üzerindeki ürün sayısı rozetini günceller.
     */
    fun sepetRozetiniGuncelle() {
        if (adminModu) return
        val toplamAdet = AppState.sepetToplamAdet()
        if (toplamAdet > 0) {
            val rozet = binding.bottomNav.getOrCreateBadge(R.id.nav_sepet)
            rozet.isVisible = true
            rozet.number = toplamAdet
        } else {
            binding.bottomNav.removeBadge(R.id.nav_sepet)
        }
    }

    /**
     * Başka ekranlardan tek satırda Katalog sekmesine dönmek için yardımcı metot.
     */
    fun katalogaGit() {
        if (adminModu) {
            binding.bottomNav.selectedItemId = R.id.nav_admin_panel
        } else {
            binding.bottomNav.selectedItemId = R.id.nav_katalog
        }
    }

    /**
     * Kendi Kitabımı Yaz veya Başka Kitaplar bölümünü istenen sekmeden açar.
     */
    fun yazarAtolyesiniAc(baslangicSekme: Int = WriterFragment.SEKME_KENDI_KITAPLARIM) {
        val baslik = if (baslangicSekme == WriterFragment.SEKME_BASKA_KITAPLAR) {
            "Başka Kitaplar"
        } else {
            "Kendi Kitabımı Yaz"
        }
        ekranDegistir(WriterFragment.newInstance(baslangicSekme), baslik)
    }

    private fun ekranDegistir(fragment: Fragment, baslik: String) {
        binding.toolbar.title = baslik
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragmentContainer, fragment)
            .commit()
    }

    private fun sansliKitapOner() {
        if (isFinishing || sansliKitapDialog?.isShowing == true) return
        val kitaplar = AppState.tumKitaplar.filter { it.satistaMi }.ifEmpty { AppState.tumKitaplar }
        if (kitaplar.isEmpty()) return

        cihaziTitret(200L)

        val secilenKitap = kitaplar.random()
        val fiyatMetni = String.format(Locale("tr", "TR"), "%.2f ₺", secilenKitap.fiyat)

        sansliKitapDialog = AlertDialog.Builder(this)
            .setTitle("Şanslı Kitap Önerisi")
            .setMessage(
                "Telefonu salladınız! Bugün sizin için seçtiğimiz kitap:\n\n" +
                    "${secilenKitap.baslik}\n" +
                    "Yazar: ${secilenKitap.yazar}\n" +
                    "Fiyat: $fiyatMetni"
            )
            .setPositiveButton("Kitabı İncele") { _, _ ->
                val intent = Intent(this, BookDetailActivity::class.java).apply {
                    putExtra("kitap_id", secilenKitap.id)
                }
                startActivity(intent)
            }
            .setNegativeButton("Kapat", null)
            .show()
    }

    @Suppress("DEPRECATION")
    private fun cihaziTitret(sureMs: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val manager = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                manager?.defaultVibrator?.vibrate(
                    VibrationEffect.createOneShot(sureMs, VibrationEffect.DEFAULT_AMPLITUDE)
                )
            } else {
                val vibrator = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    vibrator?.vibrate(
                        VibrationEffect.createOneShot(sureMs, VibrationEffect.DEFAULT_AMPLITUDE)
                    )
                } else {
                    vibrator?.vibrate(sureMs)
                }
            }
        } catch (_: Exception) {
            // Titreşim donanımı olmayan emülatörlerde sessizce geç
        }
    }
}
