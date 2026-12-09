package com.example.proje1

import android.content.Intent
import android.content.res.ColorStateList
import android.os.Bundle
import android.util.Patterns
import android.view.View
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.data.SessionManager
import com.example.proje1.databinding.ActivityRegisterBinding
import kotlinx.coroutines.launch

/**
 * [İSTER 2.1] Yeni Kullanıcı / Yönetici Kayıt Ekranı
 * Doğrulama kontrolleri sonrası kullanıcıyı Firebase Auth & Firestore'a kaydeder.
 */
class RegisterActivity : AppCompatActivity() {

    companion object {
        const val EXTRA_ADMIN_MODU = "extra_admin_modu"
    }

    private lateinit var binding: ActivityRegisterBinding
    private var adminModu = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityRegisterBinding.inflate(layoutInflater)
        setContentView(binding.root)

        adminModu = intent.getBooleanExtra(EXTRA_ADMIN_MODU, false)
        if (adminModu) {
            binding.toolbar.title = "Yönetici Hesabı Oluştur"
            binding.tvAciklama.text = "Yönetici paneline erişmek için yönetici bilgilerinizi girin."
            binding.tvAdminKayitRozet.visibility = View.VISIBLE
            binding.btnKayitOl.text = "Yönetici Kaydı Oluştur"
            binding.btnKayitOl.backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(this, R.color.accent))
        }

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.tvGirisDon.setOnClickListener { finish() }

        binding.btnKayitOl.setOnClickListener {
            kayitIsleminiBaslat()
        }
    }

    private fun kayitIsleminiBaslat() {
        val adSoyad = binding.etAdSoyad.text?.toString().orEmpty().trim()
        val eposta = binding.etEposta.text?.toString().orEmpty().trim()
        val sifre = binding.etSifre.text?.toString().orEmpty().trim()
        val sifreTekrar = binding.etSifreTekrar.text?.toString().orEmpty().trim()

        if (adSoyad.isBlank() || eposta.isBlank() || sifre.isBlank() || sifreTekrar.isBlank()) {
            hataGoster("Lütfen tüm alanları doldurun.")
            return
        }
        if (!Patterns.EMAIL_ADDRESS.matcher(eposta).matches()) {
            hataGoster("Lütfen geçerli bir e-posta adresi girin (örn. ad@gmail.com).")
            return
        }
        if (sifre.length < 6) {
            hataGoster("Şifre en az 6 karakter olmalıdır.")
            return
        }
        if (sifre != sifreTekrar) {
            hataGoster("Girilen şifreler birbiriyle eşleşmiyor.")
            return
        }

        binding.tvHata.visibility = View.GONE
        binding.btnKayitOl.isEnabled = false
        binding.btnKayitOl.text = "Hesap oluşturuluyor..."

        lifecycleScope.launch {
            val sonuc = FirebaseRepository.kayitOl(adSoyad, eposta, sifre, adminMi = adminModu)
            binding.btnKayitOl.isEnabled = true
            binding.btnKayitOl.text = if (adminModu) "Yönetici Kaydı Oluştur" else "Kayıt Ol"

            sonuc.onSuccess { kullanici ->
                // Rol yedeğini cihazda sakla ve yeni oturumu kapatıp Login ekranına yönlendir
                SessionManager.rolYedegiKaydet(this@RegisterActivity, eposta, kullanici.role)
                SessionManager.tamCikisYap(this@RegisterActivity)
                val mesaj = if (adminModu) {
                    "Yönetici hesabınız oluşturuldu! Şimdi giriş yapabilirsiniz."
                } else {
                    "Hesabınız oluşturuldu! Şimdi giriş yapabilirsiniz."
                }
                Toast.makeText(this@RegisterActivity, mesaj, Toast.LENGTH_LONG).show()
                val intent = Intent(this@RegisterActivity, LoginActivity::class.java).apply {
                    putExtra(LoginActivity.EXTRA_ONCEDEN_EPOSTA, eposta)
                    putExtra(LoginActivity.EXTRA_ADMIN_MODU, adminModu)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
                }
                startActivity(intent)
                finish()
            }.onFailure { hata ->
                hataGoster(hata.message ?: "Kayıt sırasında bir hata oluştu.")
            }
        }
    }

    private fun hataGoster(mesaj: String) {
        binding.tvHata.text = mesaj
        binding.tvHata.visibility = View.VISIBLE
    }
}
