package com.example.proje1

import android.os.Bundle
import android.view.View
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.databinding.ActivityResetPasswordBinding
import kotlinx.coroutines.launch

/**
 * [İSTER 2.1] Şifre Sıfırlama Ekranı
 * Kullanıcının e-posta adresine şifre yenileme bağlantısı gönderir.
 */
class ResetPasswordActivity : AppCompatActivity() {

    private lateinit var binding: ActivityResetPasswordBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityResetPasswordBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.btnGiriseDon.setOnClickListener { finish() }

        binding.btnSifirla.setOnClickListener {
            sifreSifirlamaGonder()
        }
    }

    private fun sifreSifirlamaGonder() {
        val eposta = binding.etEposta.text?.toString().orEmpty().trim()
        if (eposta.isBlank()) {
            durumGoster("Lütfen geçerli bir e-posta adresi girin.", basarili = false)
            return
        }

        binding.btnSifirla.isEnabled = false
        binding.btnSifirla.text = "Gönderiliyor..."

        lifecycleScope.launch {
            val sonuc = FirebaseRepository.sifreSifirla(eposta)
            binding.btnSifirla.isEnabled = true
            binding.btnSifirla.text = "Sıfırlama Bağlantısı Gönder"

            sonuc.onSuccess {
                durumGoster(
                    "Şifre sıfırlama bağlantısı '$eposta' adresine gönderildi. Gelen kutunuzu kontrol edin.",
                    basarili = true
                )
            }.onFailure { hata ->
                durumGoster(hata.message ?: "İşlem sırasında bir hata oluştu.", basarili = false)
            }
        }
    }

    private fun durumGoster(mesaj: String, basarili: Boolean) {
        binding.tvDurum.text = mesaj
        binding.tvDurum.visibility = View.VISIBLE
        if (basarili) {
            binding.tvDurum.setTextColor(ContextCompat.getColor(this, R.color.success))
            binding.tvDurum.setBackgroundColor(ContextCompat.getColor(this, R.color.success_bg))
        } else {
            binding.tvDurum.setTextColor(ContextCompat.getColor(this, R.color.danger))
            binding.tvDurum.setBackgroundColor(ContextCompat.getColor(this, R.color.danger_bg))
        }
    }
}
