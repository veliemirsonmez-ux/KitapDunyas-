package com.example.proje1

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.data.SessionManager
import com.example.proje1.databinding.ActivityLoginBinding
import kotlinx.coroutines.launch

/**
 * [İSTER 2.1] Kullanıcı ve Yönetici Giriş Ekranı.
 *
 * Mimari Kurallar:
 * - Kullanıcı Girişi ve Yönetici (Admin) Girişi kesin olarak ayrılmıştır;
 *   yönetici hesabıyla müşteri sekmesinden, müşteri hesabıyla yönetici sekmesinden giriş engellenir.
 * - "Beni Hatırla" işaretliyse ve Firebase oturumu geçerliyse kullanıcı doğrudan rolüne uygun ekrana geçer.
 * - "Beni Hatırla" işaretli DEĞİLSE uygulama açılışında eski Firebase oturumu güvenlik gereği kapatılır.
 */
class LoginActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ONCEDEN_EPOSTA = "extra_onceden_eposta"
        const val EXTRA_ADMIN_MODU = "extra_admin_modu"
    }

    private lateinit var binding: ActivityLoginBinding
    private var adminModuAktif = false
    private var kullaniciTaslakEposta = ""
    private var kullaniciTaslakSifre = ""
    private var adminTaslakEposta = ""
    private var adminTaslakSifre = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityLoginBinding.inflate(layoutInflater)
        setContentView(binding.root)

        val kayittanGelenEposta = intent.getStringExtra(EXTRA_ONCEDEN_EPOSTA).orEmpty()
        val kayittanGeldi = kayittanGelenEposta.isNotBlank()

        val beniHatirla = SessionManager.beniHatirlaAktifMi(this)
        adminModuAktif = if (kayittanGeldi) {
            intent.getBooleanExtra(EXTRA_ADMIN_MODU, false)
        } else {
            SessionManager.sonModAdminMi(this)
        }
        binding.cbBeniHatirla.isChecked = beniHatirla && !kayittanGeldi

        // 1. Önce toggle butonunu ayarla, SONRA dinleyiciyi bağla (çift tetiklemeyi önler)
        binding.toggleGirisModu.check(if (adminModuAktif) R.id.btnModAdmin else R.id.btnModKullanici)
        girisModuGuncelle()

        binding.toggleGirisModu.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            val yeniModAdmin = checkedId == R.id.btnModAdmin
            if (yeniModAdmin == adminModuAktif) return@addOnButtonCheckedListener

            // Mevcut sekmedeki e-posta ve şifre taslağını sakla ki diğer sekmeye sızmasın
            val mevcutEposta = binding.etEposta.text?.toString().orEmpty()
            val mevcutSifre = binding.etSifre.text?.toString().orEmpty()
            if (adminModuAktif) {
                adminTaslakEposta = mevcutEposta
                adminTaslakSifre = mevcutSifre
            } else {
                kullaniciTaslakEposta = mevcutEposta
                kullaniciTaslakSifre = mevcutSifre
            }

            adminModuAktif = yeniModAdmin
            girisModuGuncelle()
        }

        if (kayittanGeldi) {
            binding.etEposta.setText(kayittanGelenEposta)
            binding.etSifre.text?.clear()
            binding.etSifre.requestFocus()
        }

        // 2. Oturum başlangıç kontrolü (girisModuGuncelle'den SONRA çalışır ki buton metni ezilmesin)
        if (beniHatirla && !kayittanGeldi) {
            otomatikGirisKontrolEt()
        } else {
            FirebaseRepository.cikisYap()
            AppState.oturumuTemizle()
        }

        binding.btnGirisYap.setOnClickListener {
            girisIsleminiBaslat()
        }

        // Hızlı demo doldurma butonları (Sunum kolaylığı için)
        binding.btnDemoAdmin.setOnClickListener {
            binding.toggleGirisModu.check(R.id.btnModAdmin)
            binding.etEposta.setText("veli.emir@kocaeli.edu.tr")
            binding.etSifre.setText("123456")
            binding.tvHata.visibility = View.GONE
        }

        binding.btnDemoKullanici.setOnClickListener {
            binding.toggleGirisModu.check(R.id.btnModKullanici)
            binding.etEposta.setText("kullanici@kitapdunyasi.com")
            binding.etSifre.setText("123456")
            binding.tvHata.visibility = View.GONE
        }

        binding.tvSifremiUnuttum.setOnClickListener {
            startActivity(Intent(this, ResetPasswordActivity::class.java))
        }

        binding.tvKayitOl.setOnClickListener {
            val intent = Intent(this, RegisterActivity::class.java)
            intent.putExtra(RegisterActivity.EXTRA_ADMIN_MODU, adminModuAktif)
            startActivity(intent)
        }
    }

    /**
     * "Beni Hatırla" açıkken Firebase oturumunu kontrol eder; geçerliyse rolüne göre ana ekrana geçirir.
     * Kontrol süresince giriş butonunu kilitleyerek çakışan tıklamaları önler.
     */
    private fun otomatikGirisKontrolEt() {
        binding.btnGirisYap.isEnabled = false
        binding.btnGirisYap.text = "Oturum kontrol ediliyor..."
        lifecycleScope.launch {
            val mevcut = FirebaseRepository.mevcutOturumuYukle { eposta ->
                SessionManager.rolYedegiOku(this@LoginActivity, eposta)
            }
            if (isFinishing) return@launch
            if (mevcut != null) {
                AppState.aktifKullanici = mevcut
                startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                finish()
            } else {
                binding.btnGirisYap.isEnabled = true
                binding.btnGirisYap.text = if (adminModuAktif) "Yönetici Girişi Yap" else "Giriş Yap"
            }
        }
    }

    private fun girisModuGuncelle() {
        binding.tvHata.visibility = View.GONE
        val hedefEposta = (if (adminModuAktif) adminTaslakEposta else kullaniciTaslakEposta)
            .ifBlank { SessionManager.hatirlananEposta(this, adminModuAktif) }
        val hedefSifre = if (adminModuAktif) adminTaslakSifre else kullaniciTaslakSifre

        binding.etEposta.setText(hedefEposta)
        binding.etSifre.setText(hedefSifre)

        if (adminModuAktif) {
            binding.tvBaslik.text = "Yönetici Girişi"
            binding.tvAltBaslik.text = "Kitap, kullanıcı ve siparişleri yönetmek için yönetici hesabınla giriş yap"
            binding.tvAdminRozet.visibility = View.VISIBLE
            binding.btnGirisYap.text = "Yönetici Girişi Yap"
            binding.btnGirisYap.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.accent))
            binding.tvKayitOl.text = "Yönetici hesabın yok mu? Yönetici Kayıt Ol"
            binding.tvKayitOl.visibility = View.VISIBLE
            binding.btnDemoAdmin.visibility = View.VISIBLE
            binding.btnDemoKullanici.visibility = View.GONE
        } else {
            binding.tvBaslik.text = "Kitap Dünyası"
            binding.tvAltBaslik.text = "Favori kitaplarını keşfet, sepete ekle ve güvenle sipariş ver"
            binding.tvAdminRozet.visibility = View.GONE
            binding.btnGirisYap.text = "Giriş Yap"
            binding.btnGirisYap.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.primary))
            binding.tvKayitOl.text = "Hesabın yok mu? Kayıt Ol"
            binding.tvKayitOl.visibility = View.VISIBLE
            binding.btnDemoAdmin.visibility = View.GONE
            binding.btnDemoKullanici.visibility = View.VISIBLE
        }
    }

    private fun girisIsleminiBaslat() {
        val eposta = binding.etEposta.text?.toString().orEmpty().trim()
        val sifre = binding.etSifre.text?.toString().orEmpty().trim()

        if (eposta.isBlank() || sifre.isBlank()) {
            hataGoster("Lütfen e-posta ve şifre alanlarını doldurun.")
            return
        }

        binding.tvHata.visibility = View.GONE
        binding.btnGirisYap.isEnabled = false
        binding.btnGirisYap.text = "Giriş yapılıyor..."

        lifecycleScope.launch {
            val yedekRol = SessionManager.rolYedegiOku(this@LoginActivity, eposta)
            val sonuc = FirebaseRepository.girisYap(eposta, sifre, yedekRol)
            binding.btnGirisYap.isEnabled = true
            binding.btnGirisYap.text = if (adminModuAktif) "Yönetici Girişi Yap" else "Giriş Yap"

            sonuc.onSuccess { kullanici ->
                // Kesin rol doğrulaması: seçilen giriş sekmesi ile veritabanındaki rol eşleşmelidir
                if (adminModuAktif && !kullanici.yoneticiMi) {
                    SessionManager.tamCikisYap(this@LoginActivity)
                    hataGoster("Bu hesap yönetici yetkisine sahip değil. Lütfen Kullanıcı Girişi sekmesini kullanın.")
                    return@onSuccess
                }
                if (!adminModuAktif && kullanici.yoneticiMi) {
                    SessionManager.tamCikisYap(this@LoginActivity)
                    hataGoster("Bu hesap bir yönetici hesabıdır. Lütfen Yönetici Girişi sekmesini kullanın.")
                    return@onSuccess
                }

                SessionManager.girisTercihiniKaydet(
                    context = this@LoginActivity,
                    beniHatirla = binding.cbBeniHatirla.isChecked,
                    adminModu = adminModuAktif,
                    eposta = eposta
                )

                AppState.aktifKullanici = kullanici
                Toast.makeText(this@LoginActivity, "Hoş geldiniz, ${kullanici.adSoyad}", Toast.LENGTH_SHORT).show()
                startActivity(Intent(this@LoginActivity, MainActivity::class.java))
                finish()
            }.onFailure { hata ->
                hataGoster(hata.message ?: "Giriş başarısız. Bilgilerinizi kontrol edin.")
            }
        }
    }

    private fun hataGoster(mesaj: String) {
        binding.tvHata.text = mesaj
        binding.tvHata.visibility = View.VISIBLE
    }
}
