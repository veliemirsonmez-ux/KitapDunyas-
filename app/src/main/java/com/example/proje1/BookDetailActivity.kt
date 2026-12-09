package com.example.proje1

import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import coil.load
import com.example.proje1.data.AppState
import com.example.proje1.databinding.ActivityBookDetailBinding
import com.example.proje1.model.Kitap
import com.google.android.material.card.MaterialCardView
import java.util.Locale

/**
 * [İSTER 2.2.2 & 2.3] Kitap Detay Ekranı
 * Seçilen kitabın bilgilerini, canlı döviz kuru karşılıklarını, alternatif satıcılarını
 * gösterir ve adet seçerek sepete ekleme yapılmasını sağlar.
 */
class BookDetailActivity : AppCompatActivity() {

    private lateinit var binding: ActivityBookDetailBinding
    private var secilenAdet: Int = 1
    private var tts: TextToSpeech? = null
    private var ttsHazir = false
    private var sesliOkunuyor = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityBookDetailBinding.inflate(layoutInflater)
        setContentView(binding.root)

        binding.toolbar.setNavigationOnClickListener { finish() }

        val kitapId = intent.getStringExtra("kitap_id")
        val kitap = AppState.tumKitaplar.find { it.id == kitapId }

        if (kitap == null) {
            Toast.makeText(this, "Kitap bulunamadı.", Toast.LENGTH_SHORT).show()
            finish()
            return
        }

        bilgileriDoldur(kitap)
        sesliOzetVePaylasimiAyarla(kitap)
        alternatifSaticilariGoster(kitap)
        sepetKontrolleriniAyarla(kitap)
    }

    override fun onDestroy() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        super.onDestroy()
    }

    private fun bilgileriDoldur(kitap: Kitap) {
        binding.toolbar.title = kitap.baslik
        binding.ivKapak.load(kitap.kapakUrl) {
            crossfade(true)
        }

        binding.tvBaslik.text = kitap.baslik
        binding.tvYazar.text = kitap.yazar
        binding.tvKategori.text = kitap.kategori
        binding.tvSatici.text = kitap.saticiAdi

        if (kitap.satistaMi && kitap.stok > 0) {
            binding.tvStok.text = "Stok: ${kitap.stok} adet"
            binding.tvStok.setTextColor(ContextCompat.getColor(this, R.color.success))
            binding.tvStok.setBackgroundColor(ContextCompat.getColor(this, R.color.success_bg))
        } else {
            binding.tvStok.text = "Tükendi"
            binding.tvStok.setTextColor(ContextCompat.getColor(this, R.color.danger))
            binding.tvStok.setBackgroundColor(ContextCompat.getColor(this, R.color.danger_bg))
        }

        // [İSTER 2.3 - Web API 2] TL fiyatı ve ExchangeRate-API USD/EUR karşılıkları
        val trLocale = Locale("tr", "TR")
        val usdFiyat = kitap.fiyat * AppState.dovizKurlari.usdKuru
        val eurFiyat = kitap.fiyat * AppState.dovizKurlari.eurKuru
        binding.tvFiyatTl.text = String.format(trLocale, "%.2f ₺", kitap.fiyat)
        binding.tvDovizKarsiligi.text = String.format(
            Locale.US,
            "Canlı Kur: ≈ $%.2f  •  €%.2f",
            usdFiyat,
            eurFiyat
        )

        binding.tvAciklama.text = kitap.aciklama.ifBlank { "Bu kitap için açıklama bulunmamaktadır." }
        binding.tvSayfaSayisi.text = "Sayfa: ${if (kitap.sayfaSayisi > 0) kitap.sayfaSayisi else "-"}"
        binding.tvIsbn.text = "ISBN: ${kitap.isbn.ifBlank { "-" }}"
        binding.tvOkumaSuresi.text = "Tahmini Okuma Süresi: ${okumaSuresiMetni(kitap.sayfaSayisi)}"
    }

    private fun okumaSuresiMetni(sayfaSayisi: Int): String {
        if (sayfaSayisi <= 0) return "Sayfa bilgisi yok"
        val toplamDakika = (sayfaSayisi * 1.5).toInt().coerceAtLeast(1)
        val saat = toplamDakika / 60
        val dakika = toplamDakika % 60
        return when {
            saat > 0 && dakika > 0 -> "~$saat saat $dakika dk"
            saat > 0 -> "~$saat saat"
            else -> "~$dakika dk"
        }
    }

    private fun sesliOzetVePaylasimiAyarla(kitap: Kitap) {
        tts = TextToSpeech(this) { durum ->
            if (durum == TextToSpeech.SUCCESS) {
                val sonuc = tts?.setLanguage(Locale("tr", "TR"))
                ttsHazir = sonuc != TextToSpeech.LANG_MISSING_DATA && sonuc != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsHazir) {
                    tts?.setLanguage(Locale.getDefault())
                    ttsHazir = true
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        runOnUiThread {
                            sesliOkunuyor = false
                            binding.btnSesliOzet.text = "Özeti Dinle"
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        runOnUiThread {
                            sesliOkunuyor = false
                            binding.btnSesliOzet.text = "Özeti Dinle"
                        }
                    }
                })
            }
        }

        binding.btnSesliOzet.setOnClickListener {
            if (sesliOkunuyor) {
                tts?.stop()
                sesliOkunuyor = false
                binding.btnSesliOzet.text = "Özeti Dinle"
                return@setOnClickListener
            }
            if (!ttsHazir) {
                Toast.makeText(this, "Sesli okuma motoru hazırlanıyor, tekrar deneyin.", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val okunacakMetin = buildString {
                append("${kitap.baslik}. Yazar: ${kitap.yazar}. ")
                if (kitap.aciklama.isNotBlank()) {
                    append(kitap.aciklama)
                } else {
                    append("Kategori: ${kitap.kategori}. Satış fiyatı ${kitap.fiyat.toInt()} Türk Lirası.")
                }
            }
            sesliOkunuyor = true
            binding.btnSesliOzet.text = "Okumayı Durdur"
            tts?.speak(okunacakMetin, TextToSpeech.QUEUE_FLUSH, null, "kitap_ozet_${kitap.id}")
        }

        binding.btnPaylas.setOnClickListener {
            val trLocale = Locale("tr", "TR")
            val paylasimMetni = buildString {
                append("Kitap Dünyası'nda harika bir kitap buldum!\n\n")
                append("${kitap.baslik} — ${kitap.yazar}\n")
                append("Fiyat: ${String.format(trLocale, "%.2f ₺", kitap.fiyat)}\n")
                if (kitap.sayfaSayisi > 0) {
                    append("Sayfa: ${kitap.sayfaSayisi} (${okumaSuresiMetni(kitap.sayfaSayisi)})\n")
                }
                if (kitap.aciklama.isNotBlank()) {
                    append("\n${kitap.aciklama}")
                }
            }
            val paylasIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, kitap.baslik)
                putExtra(Intent.EXTRA_TEXT, paylasimMetni)
            }
            startActivity(Intent.createChooser(paylasIntent, "Kitabı Paylaş"))
        }
    }

    private fun alternatifSaticilariGoster(kitap: Kitap) {
        val alternatifler = AppState.tumKitaplar.filter {
            it.baslik == kitap.baslik && it.id != kitap.id
        }
        if (alternatifler.isEmpty()) {
            binding.llAlternatifSaticilarBolumu.visibility = View.GONE
            return
        }

        binding.llAlternatifSaticilarBolumu.visibility = View.VISIBLE
        binding.llAlternatifListe.removeAllViews()

        val trLocale = Locale("tr", "TR")
        for (diger in alternatifler) {
            val kart = MaterialCardView(this).apply {
                radius = 12f * resources.displayMetrics.density
                strokeWidth = (1 * resources.displayMetrics.density).toInt()
                strokeColor = ContextCompat.getColor(context, R.color.border)
                setCardBackgroundColor(ContextCompat.getColor(context, R.color.surface))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (8 * resources.displayMetrics.density).toInt()
                }
            }

            val satir = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                val pad = (14 * resources.displayMetrics.density).toInt()
                setPadding(pad, pad, pad, pad)
            }

            val tvSaticiBilgi = TextView(this).apply {
                text = "${diger.saticiAdi} (Stok: ${diger.stok})"
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
                textSize = 14f
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }

            val tvDigerFiyat = TextView(this).apply {
                text = String.format(trLocale, "%.2f ₺", diger.fiyat)
                setTextColor(ContextCompat.getColor(context, R.color.primary))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }

            satir.addView(tvSaticiBilgi)
            satir.addView(tvDigerFiyat)
            kart.addView(satir)

            kart.setOnClickListener {
                val intent = Intent(this, BookDetailActivity::class.java).apply {
                    putExtra("kitap_id", diger.id)
                }
                startActivity(intent)
                finish()
            }

            binding.llAlternatifListe.addView(kart)
        }
    }

    private fun sepetKontrolleriniAyarla(kitap: Kitap) {
        // [ROL İZOLASYONU] Yönetici hesaplarında müşteri sepet/satın alma kontrolleri tamamen gizlenir
        if (AppState.yoneticiMi) {
            binding.btnAzalt.visibility = View.GONE
            binding.btnArtir.visibility = View.GONE
            binding.tvAdet.visibility = View.GONE
            binding.btnSepeteEkle.visibility = View.GONE
            return
        }

        val satisUygun = kitap.satistaMi && kitap.stok > 0
        binding.btnAzalt.isEnabled = satisUygun
        binding.btnArtir.isEnabled = satisUygun
        binding.btnSepeteEkle.isEnabled = satisUygun

        if (!satisUygun) {
            binding.tvAdet.text = "0"
            binding.btnSepeteEkle.text = "Stokta Yok"
            return
        }

        secilenAdet = 1
        binding.tvAdet.text = secilenAdet.toString()

        binding.btnAzalt.setOnClickListener {
            if (secilenAdet > 1) {
                secilenAdet--
                binding.tvAdet.text = secilenAdet.toString()
            }
        }

        binding.btnArtir.setOnClickListener {
            if (secilenAdet < kitap.stok) {
                secilenAdet++
                binding.tvAdet.text = secilenAdet.toString()
            } else {
                Toast.makeText(this, "En fazla stok kadar (${kitap.stok}) ekleyebilirsiniz.", Toast.LENGTH_SHORT).show()
            }
        }

        binding.btnSepeteEkle.setOnClickListener {
            AppState.sepeteEkle(kitap, secilenAdet)
                .onSuccess { eklenenAdet ->
                    Toast.makeText(
                        this,
                        "${kitap.baslik} ($eklenenAdet adet) sepete eklendi.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .onFailure { hata ->
                    Toast.makeText(
                        this,
                        hata.message ?: "Kitap şu anda sepete eklenemiyor.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
        }
    }
}
