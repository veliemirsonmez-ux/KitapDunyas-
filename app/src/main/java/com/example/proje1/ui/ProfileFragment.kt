package com.example.proje1.ui

import android.content.Intent
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.proje1.LoginActivity
import com.example.proje1.R
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.data.SessionManager
import com.example.proje1.databinding.FragmentProfileBinding
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch

/**
 * [İSTER 2.1] Kullanıcı Profil, Okuma Hedefi, İstatistik ve Üyelik Yönetimi Ekranı.
 * Kullanıcının profil istatistiklerini ve yıllık okuma hedefini takip etmesini,
 * bilgilerini güncellemesini, şifre sıfırlama e-postası göndermesini,
 * üyeliğini pasifleştirmesini ve çıkış yapmasını sağlar.
 */
class ProfileFragment : Fragment() {

    private var _binding: FragmentProfileBinding? = null
    private val binding get() = _binding!!

    private var siparisDinleyici: ListenerRegistration? = null
    private var eserDinleyici: ListenerRegistration? = null

    private var alinanKitapAdedi: Int = 0
    private var yazilanEserSayisi: Int = 0
    private var yazilanBolumSayisi: Int = 0
    private var adminFavoriEserSayisi: Int = 0
    private var yillikHedef: Int = 12
    private var okunanKitap: Int = 3

    private val aktifUid: String
        get() = AppState.aktifKullanici?.uid ?: FirebaseRepository.aktifKullaniciId ?: "misafir"

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentProfileBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        kullaniciBilgileriniYukle()
        okumaHedefiVeIstatistikleriKur()
        butonlariBagla()
    }

    private fun kullaniciBilgileriniYukle() {
        val kullanici = AppState.aktifKullanici ?: return
        val adSoyad = kullanici.adSoyad.ifBlank { "Kullanıcı" }
        val basHarf = adSoyad.trim().firstOrNull()?.uppercaseChar()?.toString() ?: "K"

        binding.tvBasHarf.text = basHarf
        binding.tvAdSoyad.text = adSoyad
        binding.tvEposta.text = kullanici.eposta

        val yoneticiMi = kullanici.yoneticiMi
        binding.tvRolRozet.text = if (yoneticiMi) "Yönetici" else "Standart Kullanıcı"
        val rozetArkaPlan = if (yoneticiMi) R.color.accent_light else R.color.primary_light
        val rozetMetin = if (yoneticiMi) R.color.accent else R.color.primary
        binding.cardRolRozet.setCardBackgroundColor(ContextCompat.getColor(requireContext(), rozetArkaPlan))
        binding.tvRolRozet.setTextColor(ContextCompat.getColor(requireContext(), rozetMetin))

        binding.etAdSoyad.setText(kullanici.adSoyad)
        binding.etEposta.setText(kullanici.eposta)
    }

    private fun okumaHedefiVeIstatistikleriKur() {
        val ctx = requireContext()
        yillikHedef = SessionManager.okumaHedefiOku(ctx, aktifUid)
        okunanKitap = SessionManager.okunanKitapOku(ctx, aktifUid)
        istatistikArayuzunuGuncelle()

        // Kullanıcının satın aldığı kitap adedini canlı dinle
        siparisDinleyici = FirebaseRepository.kullaniciSiparisleriniCanliDinle(aktifUid) { siparisler ->
            alinanKitapAdedi = siparisler.sumOf { siparis ->
                siparis.kalemler.sumOf { it.adet }
            }
            if (_binding != null) istatistikArayuzunuGuncelle()
        }

        // Kullanıcının yazdığı eser/bölüm (veya yöneticinin favorilediği eser) sayısını canlı dinle
        val aktifEposta = AppState.aktifKullanici?.eposta.orEmpty()
        eserDinleyici = FirebaseRepository.yazarKitaplariniCanliDinle { eserler ->
            val benimEserler = eserler.filter {
                it.yazarId == aktifUid ||
                    (aktifEposta.isNotBlank() && it.yazarEposta.equals(aktifEposta, ignoreCase = true))
            }
            yazilanEserSayisi = benimEserler.size
            yazilanBolumSayisi = benimEserler.sumOf { it.bolumler.size }
            adminFavoriEserSayisi = eserler.count { it.favoriYoneticiIdleri.contains(aktifUid) }
            if (_binding != null) istatistikArayuzunuGuncelle()
        }

        binding.btnKitapBitirdim.setOnClickListener {
            okunanKitap += 1
            SessionManager.okunanKitapKaydet(requireContext(), aktifUid, okunanKitap)
            istatistikArayuzunuGuncelle()
            viewLifecycleOwner.lifecycleScope.launch {
                FirebaseRepository.okumaHedefiBulutaKaydet(yillikHedef, okunanKitap)
            }
            if (okunanKitap == yillikHedef) {
                mesajGoster("🎉 Tebrikler! Yıllık okuma hedefine ($yillikHedef kitap) ulaştın!")
            } else {
                mesajGoster("Harika! Okunan kitap sayın $okunanKitap oldu.")
            }
        }

        binding.btnHedefBelirle.setOnClickListener {
            hedefBelirleDialogAc()
        }
    }

    private fun istatistikArayuzunuGuncelle() {
        val b = _binding ?: return
        val yoneticiMi = AppState.yoneticiMi

        b.tvStatOkunan.text = okunanKitap.toString()
        b.tvStatAlinan.text = alinanKitapAdedi.toString()

        if (yoneticiMi) {
            b.tvStatYazilan.text = AppState.tumKitaplar.size.toString()
            b.tvStatYazilanEtiket.text = "Katalog Kitabı"
            b.tvStatFavori.text = adminFavoriEserSayisi.toString()
        } else {
            b.tvStatYazilan.text = if (yazilanEserSayisi > 0) {
                "$yazilanEserSayisi ($yazilanBolumSayisi blm)"
            } else {
                "0"
            }
            b.tvStatYazilanEtiket.text = "Yazılan Kitap"
            b.tvStatFavori.text = AppState.favoriKitapIdleri.size.toString()
        }

        val yuzde = ((okunanKitap.toDouble() / yillikHedef.coerceAtLeast(1)) * 100.0)
            .toInt()
            .coerceIn(0, 100)
        b.tvHedefDurum.text = "$okunanKitap / $yillikHedef Kitap (%$yuzde)"
        b.pbOkumaHedefi.setProgressCompat(yuzde, true)

        val tahminiSayfa = okunanKitap * 250
        val kalan = (yillikHedef - okunanKitap).coerceAtLeast(0)
        val ctx = requireContext()

        if (kalan == 0) {
            b.pbOkumaHedefi.setIndicatorColor(ContextCompat.getColor(ctx, R.color.success))
            b.tvHedefMesaj.text = "🎉 ~$tahminiSayfa sayfa okundu • Yıllık hedefine ulaştın, tebrikler!"
            b.tvHedefMesaj.setTextColor(ContextCompat.getColor(ctx, R.color.success))
        } else {
            b.pbOkumaHedefi.setIndicatorColor(ContextCompat.getColor(ctx, R.color.primary))
            b.tvHedefMesaj.text = "~$tahminiSayfa sayfa okundu • Hedefine ulaşmana $kalan kitap kaldı!"
            b.tvHedefMesaj.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
        }
    }

    private fun hedefBelirleDialogAc() {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (20 * resources.displayMetrics.density).toInt()
            setPadding(pad, pad / 2, pad, 0)
        }

        val etHedef = EditText(ctx).apply {
            hint = "Yıllık kitap hedefi (örn. 12, 24, 36)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(yillikHedef.toString())
        }
        val etOkunan = EditText(ctx).apply {
            hint = "Şu ana kadar okunan kitap sayısı"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(okunanKitap.toString())
        }
        container.addView(etHedef)
        container.addView(etOkunan)

        AlertDialog.Builder(ctx)
            .setTitle("🎯 Okuma Hedefini Düzenle")
            .setMessage("Yıllık kitap okuma hedefini ve bitirdiğin kitap sayısını belirleyebilirsin:")
            .setView(container)
            .setPositiveButton("Kaydet") { _, _ ->
                val yeniHedef = etHedef.text?.toString()?.trim()?.toIntOrNull()
                val yeniOkunan = etOkunan.text?.toString()?.trim()?.toIntOrNull()
                if (yeniHedef == null || yeniHedef <= 0) {
                    mesajGoster("Hedef en az 1 kitap olmalıdır.")
                    return@setPositiveButton
                }
                yillikHedef = yeniHedef
                okunanKitap = (yeniOkunan ?: okunanKitap).coerceAtLeast(0)
                SessionManager.okumaHedefiKaydet(ctx, aktifUid, yillikHedef)
                SessionManager.okunanKitapKaydet(ctx, aktifUid, okunanKitap)
                istatistikArayuzunuGuncelle()
                viewLifecycleOwner.lifecycleScope.launch {
                    FirebaseRepository.okumaHedefiBulutaKaydet(yillikHedef, okunanKitap)
                }
                mesajGoster("Okuma hedefin güncellendi: $okunanKitap / $yillikHedef kitap")
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun butonlariBagla() {
        // [İSTER 2.1] Ad Soyad ve E-posta güncelleme
        binding.btnBilgileriGuncelle.setOnClickListener {
            val yeniAd = binding.etAdSoyad.text?.toString()?.trim().orEmpty()
            val yeniEposta = binding.etEposta.text?.toString()?.trim().orEmpty()

            if (yeniAd.isBlank() || yeniEposta.isBlank()) {
                mesajGoster("Ad soyad ve e-posta alanları boş bırakılamaz.")
                return@setOnClickListener
            }

            binding.btnBilgileriGuncelle.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val adSonuc = FirebaseRepository.adSoyadGuncelle(yeniAd)
                val epostaSonuc = FirebaseRepository.epostaGuncelle(yeniEposta)
                binding.btnBilgileriGuncelle.isEnabled = true

                val mevcut = AppState.aktifKullanici
                if (adSonuc.isSuccess && epostaSonuc.isSuccess) {
                    if (mevcut != null) {
                        AppState.aktifKullanici = mevcut.copy(adSoyad = yeniAd, eposta = yeniEposta)
                    }
                    kullaniciBilgileriniYukle()
                    mesajGoster("Profil bilgileriniz güncellendi.")
                } else {
                    // Kısmi başarı durumunda lokal durumu güncel tut
                    if (mevcut != null) {
                        AppState.aktifKullanici = mevcut.copy(
                            adSoyad = if (adSonuc.isSuccess) yeniAd else mevcut.adSoyad,
                            eposta = if (epostaSonuc.isSuccess) yeniEposta else mevcut.eposta
                        )
                        kullaniciBilgileriniYukle()
                    }
                    val hata = adSonuc.exceptionOrNull()?.localizedMessage
                        ?: epostaSonuc.exceptionOrNull()?.localizedMessage
                        ?: "Bilgiler güncellenirken hata oluştu."
                    mesajGoster(hata)
                }
            }
        }

        // [İSTER 2.1] Şifre sıfırlama e-postası gönderme
        binding.btnSifreSifirla.setOnClickListener {
            val eposta = binding.etEposta.text?.toString()?.trim()
                ?.ifBlank { AppState.aktifKullanici?.eposta.orEmpty() }
                .orEmpty()

            if (eposta.isBlank()) {
                mesajGoster("Geçerli bir e-posta adresi bulunamadı.")
                return@setOnClickListener
            }

            binding.btnSifreSifirla.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val sonuc = FirebaseRepository.sifreSifirla(eposta)
                binding.btnSifreSifirla.isEnabled = true
                if (sonuc.isSuccess) {
                    mesajGoster("Şifre sıfırlama bağlantısı $eposta adresine gönderildi.")
                } else {
                    mesajGoster(sonuc.exceptionOrNull()?.localizedMessage ?: "Şifre sıfırlama gönderilemedi.")
                }
            }
        }

        // [İSTER 2.1] Üyeliği pasifleştirme / dondurma (Onay dialoglu)
        binding.btnHesabiPasiflestir.setOnClickListener {
            AlertDialog.Builder(requireContext())
                .setTitle("Üyeliği Pasifleştir")
                .setMessage("Hesabınız pasifleştirilecek ve oturumunuz kapatılacaktır. Devam etmek istiyor musunuz?")
                .setPositiveButton("Evet, Pasifleştir") { _, _ ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        val sonuc = FirebaseRepository.hesabiPasiflestir()
                        if (sonuc.isSuccess) {
                            mesajGoster("Üyeliğiniz pasifleştirildi.")
                            SessionManager.tamCikisYap(requireContext())
                            girisEkraninaDon()
                        } else {
                            mesajGoster(sonuc.exceptionOrNull()?.localizedMessage ?: "İşlem başarısız.")
                        }
                    }
                }
                .setNegativeButton("Vazgeç", null)
                .show()
        }

        // [İSTER 2.1] Oturumu kapatma (merkezi tam temizlik)
        binding.btnCikisYap.setOnClickListener {
            SessionManager.tamCikisYap(requireContext())
            girisEkraninaDon()
        }
    }

    private fun girisEkraninaDon() {
        val intent = Intent(requireContext(), LoginActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        startActivity(intent)
    }

    private fun mesajGoster(mesaj: String) {
        if (isAdded) {
            Toast.makeText(requireContext(), mesaj, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        siparisDinleyici?.remove()
        siparisDinleyici = null
        eserDinleyici?.remove()
        eserDinleyici = null
        _binding = null
    }
}
