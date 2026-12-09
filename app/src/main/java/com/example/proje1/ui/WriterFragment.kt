package com.example.proje1.ui

import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.proje1.R
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.databinding.DialogBolumFormBinding
import com.example.proje1.databinding.DialogTeklifFormBinding
import com.example.proje1.databinding.DialogYazarKitapFormBinding
import com.example.proje1.databinding.FragmentWriterBinding
import com.example.proje1.databinding.ItemYazarKitabiBinding
import com.example.proje1.model.KitapBolumu
import com.example.proje1.model.YazarKitabi
import com.example.proje1.model.YazarTeklifi
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Kendi Kitabımı Yaz / Başka Kitaplar / Yönetici Eser & Teklif Ekranı.
 * - Kullanıcı (USER): Kendi kitap taslaklarını ve bölümlerini yazar; eklenen kitaplar hem
 *   diğer kullanıcıların 'Başka Kitaplar' bölümüne hem de yöneticilerin 'Eserler' sekmesine düşer.
 *   Yazar kendi kitabının üstüne dokunduğunda yöneticilerin gönderdiği teklif ve favori bildirimlerini görür.
 * - Yönetici (ADMIN): Tüm kullanıcı kitaplarını okur, favoriler ve 'Kitaba Talibim' ile fiyat teklifi gönderir.
 */
class WriterFragment : Fragment() {

    companion object {
        private const val ARG_BASLANGIC_SEKME = "arg_baslangic_sekme"
        const val SEKME_KENDI_KITAPLARIM = 0
        const val SEKME_BASKA_KITAPLAR = 1
        const val SEKME_BILDIRIMLER = 2

        fun newInstance(baslangicSekme: Int = SEKME_KENDI_KITAPLARIM): WriterFragment {
            return WriterFragment().apply {
                arguments = Bundle().apply {
                    putInt(ARG_BASLANGIC_SEKME, baslangicSekme)
                }
            }
        }
    }

    private var _binding: FragmentWriterBinding? = null
    private val binding get() = _binding!!

    private var eserDinleyici: ListenerRegistration? = null
    private var tumEserler: List<YazarKitabi> = emptyList()
    private var seciliFiltreId: Int = R.id.chipEser1

    // Türkçe Sesli Okuma (Text-to-Speech) durumu
    private var tts: TextToSpeech? = null
    private var ttsHazir: Boolean = false
    private var okunanKitapId: String? = null
    private var aktifDialogSesButonu: MaterialButton? = null

    private lateinit var adapter: YazarKitabiAdapter

    private val adminModu: Boolean get() = AppState.yoneticiMi
    private val aktifUid: String get() = AppState.aktifKullanici?.uid ?: FirebaseRepository.aktifKullaniciId ?: ""
    private val aktifEposta: String get() = AppState.aktifKullanici?.eposta.orEmpty()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentWriterBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        sesliOkumayiHazirla()
        rolArayuzunuKur()
        listeyiKur()

        eserDinleyici = FirebaseRepository.yazarKitaplariniCanliDinle { liste ->
            tumEserler = liste
            if (_binding != null) {
                listeyiFiltrele()
            }
        }
    }

    private fun sesliOkumayiHazirla() {
        tts = TextToSpeech(requireContext()) { durum ->
            if (durum == TextToSpeech.SUCCESS) {
                val sonuc = tts?.setLanguage(Locale("tr", "TR"))
                ttsHazir = sonuc != TextToSpeech.LANG_MISSING_DATA &&
                    sonuc != TextToSpeech.LANG_NOT_SUPPORTED
                if (!ttsHazir) {
                    tts?.setLanguage(Locale.getDefault())
                    ttsHazir = true
                }
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {}
                    override fun onDone(utteranceId: String?) {
                        activity?.runOnUiThread {
                            okunanKitapId = null
                            if (_binding != null) adapter.okunanKitabiGuncelle(null)
                            aktifDialogSesButonu?.text = "🔊 Kitabı ve Bölümleri Sesli Dinle"
                        }
                    }
                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        activity?.runOnUiThread {
                            okunanKitapId = null
                            if (_binding != null) adapter.okunanKitabiGuncelle(null)
                            aktifDialogSesButonu?.text = "🔊 Kitabı ve Bölümleri Sesli Dinle"
                        }
                    }
                })
            }
        }
    }

    private fun kitabiSesliOkuVeyaDurdur(kitap: YazarKitabi, dialogButonu: MaterialButton? = null) {
        if (okunanKitapId == kitap.id) {
            tts?.stop()
            okunanKitapId = null
            adapter.okunanKitabiGuncelle(null)
            dialogButonu?.text = "🔊 Kitabı ve Bölümleri Sesli Dinle"
            aktifDialogSesButonu?.text = "🔊 Kitabı ve Bölümleri Sesli Dinle"
            return
        }
        if (!ttsHazir) {
            mesajGoster("Sesli okuma motoru hazırlanıyor, bir saniye sonra tekrar deneyin.")
            return
        }

        val okunacakMetin = buildString {
            append("${kitap.baslik}. Yazar: ${kitap.yazarAdi}. ")
            if (kitap.ozet.isNotBlank()) {
                append("${kitap.ozet} ")
            }
            if (kitap.bolumler.isEmpty()) {
                append("Bu kitaba henüz bölüm eklenmemiştir.")
            } else {
                for (bolum in kitap.bolumler) {
                    append("${bolum.baslik}. ${bolum.icerik} ")
                }
            }
        }

        okunanKitapId = kitap.id
        adapter.okunanKitabiGuncelle(kitap.id)
        dialogButonu?.text = "⏹ Okumayı Durdur"
        tts?.speak(okunacakMetin, TextToSpeech.QUEUE_FLUSH, null, "yazar_kitap_${kitap.id}")
    }

    private fun rolArayuzunuKur() {
        if (adminModu) {
            binding.tvBannerBaslik.text = "Yazar Eserleri & Yayıncı Teklif Paneli"
            binding.tvBannerAciklama.text =
                "Kullanıcıların yazdığı tüm kitaplar buraya düşer. Bölümleri okuyabilir, beğendiklerinizi favorileyebilir ve 'Kitaba Talibim' ile fiyat teklifi gönderebilirsiniz."
            binding.btnYeniKitapBaslat.visibility = View.GONE
            binding.chipEser1.text = "Tüm Eserler"
            binding.chipEser2.text = "♥ Favorilerim"
            binding.chipEser3.text = "Teklif Verdiklerim"
            seciliFiltreId = R.id.chipEser1
            binding.chipGroupEserFiltre.check(R.id.chipEser1)
        } else {
            binding.tvBannerBaslik.text = "Kendi Kitabımı Yaz & Başka Kitaplar"
            binding.tvBannerAciklama.text =
                "Kendi kitabınızı ve bölümlerinizi yazın — kitabınız hem 'Başka Kitaplar' bölümüne hem de yöneticilere düşer. Yöneticilerden gelen fiyat teklifi bildirimlerini görmek için kitabınızın üstüne dokunun!"
            binding.btnYeniKitapBaslat.visibility = View.VISIBLE
            binding.btnYeniKitapBaslat.text = "+ Yeni Kitap Başlat / Bölüm Yaz"
            binding.btnYeniKitapBaslat.setOnClickListener { yeniKitapDialogAc() }
            binding.chipEser1.text = "Kendi Kitaplarım"
            binding.chipEser2.text = "Başka Kitaplar"
            binding.chipEser3.text = "🔔 Teklif Bildirimleri"

            val baslangicSekme = arguments?.getInt(ARG_BASLANGIC_SEKME, SEKME_KENDI_KITAPLARIM)
                ?: SEKME_KENDI_KITAPLARIM
            seciliFiltreId = when (baslangicSekme) {
                SEKME_BASKA_KITAPLAR -> R.id.chipEser2
                SEKME_BILDIRIMLER -> R.id.chipEser3
                else -> R.id.chipEser1
            }
            binding.chipGroupEserFiltre.check(seciliFiltreId)
        }

        binding.chipGroupEserFiltre.setOnCheckedStateChangeListener { _, checkedIds ->
            seciliFiltreId = checkedIds.firstOrNull() ?: R.id.chipEser1
            listeyiFiltrele()
        }
    }

    private fun listeyiKur() {
        adapter = YazarKitabiAdapter(
            adminModu = adminModu,
            aktifUid = aktifUid,
            benimKitabimMi = { kitap -> benimKitabim(kitap) },
            onKartTikla = { kitap ->
                if (!adminModu && benimKitabim(kitap)) {
                    // Yazar kendi kitabının üstüne bastığında gelen teklif/favori bildirimlerini aç
                    bildirimlerVeTekliflerDialogAc(kitap)
                } else {
                    // Diğer kullanıcılar veya yöneticiler tıklayınca bölümleri okuma ekranı açılır
                    bolumleriOkuDialogAc(kitap)
                }
            },
            onOku = { kitap -> bolumleriOkuDialogAc(kitap) },
            onSesliDinle = { kitap -> kitabiSesliOkuVeyaDurdur(kitap) },
            onBolumEkle = { kitap -> bolumEkleDialogAc(kitap) },
            onFavoriToggle = { kitap -> favoriDegistir(kitap) },
            onTeklifVer = { kitap -> teklifVerDialogAc(kitap) },
            onTeklifleriGor = { kitap -> bildirimlerVeTekliflerDialogAc(kitap) },
            onSil = { kitap -> kitapSilOnayDialogAc(kitap) }
        )
        binding.rvYazarKitaplari.layoutManager = LinearLayoutManager(requireContext())
        binding.rvYazarKitaplari.adapter = adapter
    }

    private fun benimKitabim(kitap: YazarKitabi): Boolean {
        if (aktifUid.isNotBlank() && kitap.yazarId == aktifUid) return true
        if (aktifEposta.isNotBlank() && kitap.yazarEposta.equals(aktifEposta, ignoreCase = true)) return true
        return false
    }

    private fun listeyiFiltrele() {
        val filtrelenmis = if (adminModu) {
            when (seciliFiltreId) {
                R.id.chipEser2 -> tumEserler.filter { it.favoriYoneticiIdleri.contains(aktifUid) }
                R.id.chipEser3 -> tumEserler.filter { eser ->
                    eser.teklifler.any { it.yoneticiId == aktifUid }
                }
                else -> tumEserler
            }
        } else {
            // Kullanıcı sekmesindeki teklif bildirim sayısını chip üzerinde göster
            val bekleyenBildirimSayisi = tumEserler
                .filter { benimKitabim(it) }
                .sumOf { it.teklifler.size }
            binding.chipEser3.text = if (bekleyenBildirimSayisi > 0) {
                "🔔 Teklif Bildirimleri ($bekleyenBildirimSayisi)"
            } else {
                "🔔 Teklif Bildirimleri"
            }

            when (seciliFiltreId) {
                R.id.chipEser1 -> tumEserler.filter { benimKitabim(it) }
                R.id.chipEser2 -> tumEserler // Başka Kitaplar: eklenen tüm kullanıcı kitapları burada görünür
                R.id.chipEser3 -> tumEserler.filter {
                    benimKitabim(it) && (it.teklifler.isNotEmpty() || it.favoriYoneticiIdleri.isNotEmpty())
                }
                else -> tumEserler
            }
        }

        adapter.guncelle(filtrelenmis)
        binding.tvBosEser.visibility = if (filtrelenmis.isEmpty()) View.VISIBLE else View.GONE
        binding.tvBosEser.text = when {
            !adminModu && seciliFiltreId == R.id.chipEser1 ->
                "Henüz kendi kitabınızı yazmadınız. Yukarıdaki '+ Yeni Kitap Başlat / Bölüm Yaz' butonuna dokunarak ilk kitabınızı ekleyin!"
            !adminModu && seciliFiltreId == R.id.chipEser3 ->
                "Henüz kitaplarınıza gelen bir yönetici teklifi veya favori bildirimi bulunmuyor."
            adminModu && seciliFiltreId == R.id.chipEser2 ->
                "Henüz favorilediğiniz bir yazar eseri yok. Kalp (♡) ikonuna basarak eserleri favorileyebilirsiniz."
            else -> "Bu bölümde henüz kitap bulunmuyor."
        }
    }

    private fun favoriDegistir(kitap: YazarKitabi) {
        if (aktifUid.isBlank()) return
        viewLifecycleOwner.lifecycleScope.launch {
            val sonuc = FirebaseRepository.yazarKitabiFavoriToggle(kitap.id, aktifUid)
            sonuc.onSuccess { eklendi ->
                mesajGoster(
                    if (eklendi) "'${kitap.baslik}' favorilerinize eklendi."
                    else "'${kitap.baslik}' favorilerden çıkarıldı."
                )
            }
        }
    }

    /**
     * Kullanıcının yeni kitap taslağı (ve isteğe bağlı 1. bölümü) oluşturması için form.
     * Oluşturulan kitap hem 'Başka Kitaplar' bölümüne hem de yöneticilerin 'Eserler' sekmesine düşer.
     */
    private fun yeniKitapDialogAc() {
        val formBinding = DialogYazarKitapFormBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Kendi Kitabımı Yaz — Yeni Kitap")
            .setView(formBinding.root)
            .setPositiveButton("Kitabı Yayınla", null)
            .setNegativeButton("İptal", null)
            .create()

        dialog.setOnShowListener {
            val btnOlustur = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnOlustur.setOnClickListener {
                val baslik = formBinding.etKitapBaslik.text?.toString()?.trim().orEmpty()
                if (baslik.isBlank()) {
                    formBinding.etKitapBaslik.error = "Kitap başlığı zorunludur"
                    formBinding.etKitapBaslik.requestFocus()
                    return@setOnClickListener
                }
                val kategori = formBinding.etKitapKategori.text?.toString()?.trim().orEmpty().ifBlank { "Roman" }
                val ozet = formBinding.etKitapOzet.text?.toString()?.trim().orEmpty()
                val ilkBolumBaslik = formBinding.etIlkBolumBaslik.text?.toString()?.trim().orEmpty()
                val ilkBolumIcerik = formBinding.etIlkBolumIcerik.text?.toString()?.trim().orEmpty()

                val bolumler = if (ilkBolumIcerik.isNotBlank()) {
                    listOf(
                        KitapBolumu(
                            id = "bolum_${System.currentTimeMillis()}",
                            bolumNo = 1,
                            baslik = ilkBolumBaslik.ifBlank { "Bölüm 1" },
                            icerik = ilkBolumIcerik,
                            olusturmaTarihi = System.currentTimeMillis()
                        )
                    )
                } else {
                    emptyList()
                }

                val yeniKitap = YazarKitabi(
                    yazarId = aktifUid,
                    yazarAdi = AppState.aktifKullanici?.adSoyad?.ifBlank { "Yazar" } ?: "Yazar",
                    yazarEposta = aktifEposta,
                    baslik = baslik,
                    kategori = kategori,
                    ozet = ozet.ifBlank { "Yazar tarafından eklenen özgün kitap." },
                    bolumler = bolumler,
                    olusturmaTarihi = System.currentTimeMillis()
                )

                btnOlustur.isEnabled = false
                btnOlustur.text = "Yayınlanıyor..."
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.yazarKitabiOlustur(yeniKitap)
                    if (!isAdded) return@launch
                    if (sonuc.isSuccess) {
                        mesajGoster("'$baslik' eklendi! Hem Başka Kitaplar bölümüne hem yöneticilere düştü.")
                        dialog.dismiss()
                    } else {
                        btnOlustur.isEnabled = true
                        btnOlustur.text = "Kitabı Yayınla"
                        mesajGoster(sonuc.exceptionOrNull()?.localizedMessage ?: "Kitap oluşturulamadı.")
                    }
                }
            }
        }
        dialog.show()
    }

    /**
     * Kullanıcının mevcut kitabına yeni bir bölüm yazması için form.
     */
    private fun bolumEkleDialogAc(kitap: YazarKitabi) {
        val formBinding = DialogBolumFormBinding.inflate(layoutInflater)
        val siradakiNo = kitap.bolumler.size + 1
        formBinding.etBolumBaslik.setText("Bölüm $siradakiNo: ")

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("${kitap.baslik} — Yeni Bölüm Yaz")
            .setView(formBinding.root)
            .setPositiveButton("Bölümü Kaydet", null)
            .setNegativeButton("İptal", null)
            .create()

        dialog.setOnShowListener {
            val btnKaydet = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnKaydet.setOnClickListener {
                val bolumBaslik = formBinding.etBolumBaslik.text?.toString()?.trim().orEmpty()
                val bolumIcerik = formBinding.etBolumIcerik.text?.toString()?.trim().orEmpty()
                if (bolumIcerik.isBlank()) {
                    formBinding.etBolumIcerik.error = "Lütfen bölüm metnini yazın"
                    formBinding.etBolumIcerik.requestFocus()
                    return@setOnClickListener
                }

                btnKaydet.isEnabled = false
                btnKaydet.text = "Kaydediliyor..."
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.yazarKitabinaBolumEkle(
                        kitapId = kitap.id,
                        bolumBaslik = bolumBaslik.ifBlank { "Bölüm $siradakiNo" },
                        bolumIcerik = bolumIcerik
                    )
                    if (!isAdded) return@launch
                    if (sonuc.isSuccess) {
                        mesajGoster("Bölüm $siradakiNo eklendi!")
                        dialog.dismiss()
                    } else {
                        btnKaydet.isEnabled = true
                        btnKaydet.text = "Bölümü Kaydet"
                        mesajGoster("Bölüm kaydedilemedi.")
                    }
                }
            }
        }
        dialog.show()
    }

    /**
     * Kitabın tüm bölümlerini okuma penceresi.
     * Yönetici okurken doğrudan favorileyebilir veya "Kitaba Talibim" fiyat teklifi sunabilir.
     */
    private fun bolumleriOkuDialogAc(kitap: YazarKitabi) {
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()

        val scroll = ScrollView(ctx)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        val tvUstBilgi = TextView(ctx).apply {
            text = "Yazar: ${kitap.yazarAdi}  •  Tür: ${kitap.kategori}\n\n${kitap.ozet}"
            setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
            textSize = 13f
        }
        container.addView(tvUstBilgi)

        // Okuma penceresi içinde doğrudan Sesli Dinle / Durdur butonu
        val btnDialogDinle = MaterialButton(ctx).apply {
            text = if (okunanKitapId == kitap.id) "⏹ Okumayı Durdur" else "🔊 Kitabı ve Bölümleri Sesli Dinle"
            isAllCaps = false
            setBackgroundColor(ContextCompat.getColor(ctx, R.color.accent))
            setTextColor(ContextCompat.getColor(ctx, R.color.white))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = (10 * density).toInt()
            }
            setOnClickListener {
                kitabiSesliOkuVeyaDurdur(kitap, this)
            }
        }
        aktifDialogSesButonu = btnDialogDinle
        container.addView(btnDialogDinle)

        if (kitap.bolumler.isEmpty()) {
            val tvBos = TextView(ctx).apply {
                text = "\nBu kitaba henüz bölüm eklenmemiş."
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                textSize = 14f
            }
            container.addView(tvBos)
        } else {
            for (bolum in kitap.bolumler) {
                val kart = MaterialCardView(ctx).apply {
                    radius = 10f * density
                    strokeWidth = (1 * density).toInt()
                    strokeColor = ContextCompat.getColor(ctx, R.color.border)
                    setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surface))
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (12 * density).toInt()
                    }
                }
                val ic = LinearLayout(ctx).apply {
                    orientation = LinearLayout.VERTICAL
                    val icPad = (12 * density).toInt()
                    setPadding(icPad, icPad, icPad, icPad)
                }
                val tvBolumBaslik = TextView(ctx).apply {
                    text = bolum.baslik.ifBlank { "Bölüm ${bolum.bolumNo}" }
                    setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                    textSize = 15f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                }
                val tvBolumMetin = TextView(ctx).apply {
                    text = bolum.icerik
                    setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                    textSize = 14f
                    setLineSpacing(6f, 1.15f)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (6 * density).toInt()
                    }
                }
                ic.addView(tvBolumBaslik)
                ic.addView(tvBolumMetin)
                kart.addView(ic)
                container.addView(kart)
            }
        }

        scroll.addView(container)

        val builder = AlertDialog.Builder(ctx)
            .setTitle(kitap.baslik)
            .setView(scroll)
            .setNegativeButton("Kapat", null)

        if (adminModu) {
            val favorideMi = kitap.favoriYoneticiIdleri.contains(aktifUid)
            builder.setPositiveButton("Kitaba Talibim") { _, _ ->
                teklifVerDialogAc(kitap)
            }
            builder.setNeutralButton(if (favorideMi) "Favoriden Çıkar" else "♥ Favorile") { _, _ ->
                favoriDegistir(kitap)
            }
        } else if (benimKitabim(kitap)) {
            builder.setPositiveButton("+ Yeni Bölüm Yaz") { _, _ ->
                bolumEkleDialogAc(kitap)
            }
            builder.setNeutralButton("🔔 Bildirimler (${kitap.teklifler.size})") { _, _ ->
                bildirimlerVeTekliflerDialogAc(kitap)
            }
        }

        val dialog = builder.create()
        dialog.setOnDismissListener {
            if (aktifDialogSesButonu == btnDialogDinle) {
                aktifDialogSesButonu = null
            }
        }
        dialog.show()
    }

    /**
     * Yöneticinin "Kitaba Talibim" diyerek kullanıcıya fiyat ve mesaj teklifi sunduğu pencere.
     */
    private fun teklifVerDialogAc(kitap: YazarKitabi) {
        val formBinding = DialogTeklifFormBinding.inflate(layoutInflater)
        formBinding.tvTeklifHedefBilgi.text =
            "Eser: ${kitap.baslik}\nYazar: ${kitap.yazarAdi} (${kitap.bolumler.size} Bölüm)"
        formBinding.etTeklifFiyat.setText("10000")
        formBinding.etTeklifMesaj.setText(
            "Kitabınızı beğendik! Yayın ve dağıtım hakları için bu fiyat teklifini sunuyoruz."
        )

        val dialog = AlertDialog.Builder(requireContext())
            .setTitle("Kitaba Talibim — Fiyat Teklifi Gönder")
            .setView(formBinding.root)
            .setPositiveButton("Teklifi Gönder", null)
            .setNegativeButton("İptal", null)
            .create()

        dialog.setOnShowListener {
            val btnGonder = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnGonder.setOnClickListener {
                val fiyat = formBinding.etTeklifFiyat.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull()
                if (fiyat == null || fiyat <= 0.0) {
                    formBinding.etTeklifFiyat.error = "Geçerli bir teklif tutarı girin (örn. 15000)"
                    formBinding.etTeklifFiyat.requestFocus()
                    return@setOnClickListener
                }
                val mesaj = formBinding.etTeklifMesaj.text?.toString()?.trim().orEmpty()
                val aktif = AppState.aktifKullanici
                val yoneticiAdi = aktif?.adSoyad?.ifBlank { "Yönetici" } ?: "Yönetici"
                val magazaAdi = aktif?.magazaAdi?.ifBlank { null } ?: "$yoneticiAdi Yayınevi"

                val yeniTeklif = YazarTeklifi(
                    yoneticiId = aktifUid,
                    yoneticiAdi = yoneticiAdi,
                    magazaAdi = magazaAdi,
                    teklifFiyat = fiyat,
                    mesaj = mesaj.ifBlank { "Kitabınıza talibiz." },
                    durum = "Bekliyor"
                )

                btnGonder.isEnabled = false
                btnGonder.text = "Gönderiliyor..."
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.yazarKitabinaTeklifVer(kitap.id, yeniTeklif)
                    if (!isAdded) return@launch
                    if (sonuc.isSuccess) {
                        val tutarMetin = String.format(Locale("tr", "TR"), "%.2f ₺", fiyat)
                        mesajGoster("'${kitap.baslik}' için $tutarMetin teklif bildirimi yazara gönderildi!")
                        dialog.dismiss()
                    } else {
                        btnGonder.isEnabled = true
                        btnGonder.text = "Teklifi Gönder"
                        mesajGoster("Teklif gönderilemedi.")
                    }
                }
            }
        }
        dialog.show()
    }

    /**
     * Yazar kendi kitabının üstüne bastığında açılan Bildirimler & Fiyat Teklifleri penceresi.
     * Yöneticilerin gönderdiği favori bildirimlerini ve fiyat tekliflerini gösterir; Kabul/Red yapılabilir.
     */
    private fun bildirimlerVeTekliflerDialogAc(kitap: YazarKitabi) {
        val ctx = requireContext()
        val density = resources.displayMetrics.density
        val pad = (16 * density).toInt()
        val tarihFormati = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
        val trLocale = Locale("tr", "TR")

        val scroll = ScrollView(ctx)
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }

        // Favori bildirimi kutusu
        if (kitap.favoriYoneticiIdleri.isNotEmpty()) {
            val tvFavBildirim = TextView(ctx).apply {
                text = "♥ ${kitap.favoriYoneticiIdleri.size} yönetici/yayınevi bu kitabınızı favoriledi!"
                setTextColor(ContextCompat.getColor(ctx, R.color.danger))
                setBackgroundColor(ContextCompat.getColor(ctx, R.color.danger_bg))
                val p = (10 * density).toInt()
                setPadding(p, p, p, p)
                textSize = 13f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * density).toInt()
                }
            }
            container.addView(tvFavBildirim)
        }

        val tvBolumBaslik = TextView(ctx).apply {
            text = "🔔 Yöneticilerden Gelen Fiyat Teklifleri (${kitap.teklifler.size})"
            setTextColor(ContextCompat.getColor(ctx, R.color.primary_dark))
            textSize = 14f
            setTypeface(typeface, android.graphics.Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = (8 * density).toInt()
            }
        }
        container.addView(tvBolumBaslik)

        if (kitap.teklifler.isEmpty()) {
            val tvBos = TextView(ctx).apply {
                text = "Bu kitabınıza henüz bir yönetici fiyat teklifi göndermemiş.\n\nYeni bölümler ekledikçe yöneticilerin dikkatini çekebilirsiniz!"
                setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
                textSize = 13f
            }
            container.addView(tvBos)
        }

        val dialog = AlertDialog.Builder(ctx)
            .setTitle("🔔 Bildirimler — ${kitap.baslik}")
            .setView(scroll)
            .setPositiveButton("Bölümleri Oku") { _, _ -> bolumleriOkuDialogAc(kitap) }
            .setNeutralButton("+ Bölüm Yaz") { _, _ -> bolumEkleDialogAc(kitap) }
            .setNegativeButton("Kapat", null)
            .create()

        for (teklif in kitap.teklifler) {
            val kart = MaterialCardView(ctx).apply {
                radius = 10f * density
                strokeWidth = (1 * density).toInt()
                strokeColor = ContextCompat.getColor(ctx, R.color.border)
                setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.surface))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    bottomMargin = (10 * density).toInt()
                }
            }
            val ic = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                val icPad = (12 * density).toInt()
                setPadding(icPad, icPad, icPad, icPad)
            }

            val tvFiyat = TextView(ctx).apply {
                text = "Teklif: ${String.format(trLocale, "%,.2f ₺", teklif.teklifFiyat)}  •  ${teklif.durum}"
                val renk = when (teklif.durum) {
                    "Kabul Edildi" -> R.color.success
                    "Reddedildi" -> R.color.danger
                    else -> R.color.accent
                }
                setTextColor(ContextCompat.getColor(ctx, renk))
                textSize = 15f
                setTypeface(typeface, android.graphics.Typeface.BOLD)
            }
            val tvYonetici = TextView(ctx).apply {
                val tarih = if (teklif.olusturmaTarihi > 0L) {
                    " (${tarihFormati.format(Date(teklif.olusturmaTarihi))})"
                } else ""
                text = "Gönderen: ${teklif.magazaAdi.ifBlank { teklif.yoneticiAdi }}$tarih"
                setTextColor(ContextCompat.getColor(ctx, R.color.primary_dark))
                textSize = 13f
            }
            val tvMesaj = TextView(ctx).apply {
                text = teklif.mesaj
                setTextColor(ContextCompat.getColor(ctx, R.color.text_primary))
                textSize = 13f
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = (4 * density).toInt()
                }
            }

            ic.addView(tvFiyat)
            ic.addView(tvYonetici)
            ic.addView(tvMesaj)

            if (teklif.durum == "Bekliyor" && benimKitabim(kitap)) {
                val butonSatir = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply {
                        topMargin = (8 * density).toInt()
                    }
                }
                val btnKabul = MaterialButton(ctx).apply {
                    text = "Kabul Et"
                    isAllCaps = false
                    setBackgroundColor(ContextCompat.getColor(ctx, R.color.success))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                        marginEnd = (6 * density).toInt()
                    }
                    setOnClickListener {
                        viewLifecycleOwner.lifecycleScope.launch {
                            FirebaseRepository.teklifDurumGuncelle(kitap.id, teklif.id, "Kabul Edildi")
                            mesajGoster("Teklif kabul edildi! Tebrikler.")
                            dialog.dismiss()
                        }
                    }
                }
                val btnRed = MaterialButton(ctx, null, com.google.android.material.R.attr.materialButtonOutlinedStyle).apply {
                    text = "Reddet"
                    isAllCaps = false
                    setTextColor(ContextCompat.getColor(ctx, R.color.danger))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener {
                        viewLifecycleOwner.lifecycleScope.launch {
                            FirebaseRepository.teklifDurumGuncelle(kitap.id, teklif.id, "Reddedildi")
                            mesajGoster("Teklif reddedildi.")
                            dialog.dismiss()
                        }
                    }
                }
                butonSatir.addView(btnKabul)
                butonSatir.addView(btnRed)
                ic.addView(butonSatir)
            }

            kart.addView(ic)
            container.addView(kart)
        }

        scroll.addView(container)
        dialog.show()
    }

    private fun kitapSilOnayDialogAc(kitap: YazarKitabi) {
        AlertDialog.Builder(requireContext())
            .setTitle("Kitabı Sil")
            .setMessage("\"${kitap.baslik}\" kitabını ve tüm bölümlerini silmek istiyor musunuz?")
            .setPositiveButton("Sil") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    FirebaseRepository.yazarKitabiSil(kitap.id)
                    mesajGoster("Kitap silindi.")
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    private fun mesajGoster(mesaj: String) {
        if (isAdded) {
            Toast.makeText(requireContext(), mesaj, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        tts?.stop()
        tts?.shutdown()
        tts = null
        ttsHazir = false
        okunanKitapId = null
        aktifDialogSesButonu = null
        eserDinleyici?.remove()
        eserDinleyici = null
        _binding = null
    }

    private class YazarKitabiAdapter(
        private val adminModu: Boolean,
        private val aktifUid: String,
        private val benimKitabimMi: (YazarKitabi) -> Boolean,
        private val onKartTikla: (YazarKitabi) -> Unit,
        private val onOku: (YazarKitabi) -> Unit,
        private val onSesliDinle: (YazarKitabi) -> Unit,
        private val onBolumEkle: (YazarKitabi) -> Unit,
        private val onFavoriToggle: (YazarKitabi) -> Unit,
        private val onTeklifVer: (YazarKitabi) -> Unit,
        private val onTeklifleriGor: (YazarKitabi) -> Unit,
        private val onSil: (YazarKitabi) -> Unit
    ) : RecyclerView.Adapter<YazarKitabiAdapter.EserVH>() {

        private var liste: List<YazarKitabi> = emptyList()
        private var okunanKitapId: String? = null
        private val trLocale = Locale("tr", "TR")

        fun guncelle(yeniListe: List<YazarKitabi>) {
            liste = yeniListe
            notifyDataSetChanged()
        }

        fun okunanKitabiGuncelle(kitapId: String?) {
            okunanKitapId = kitapId
            notifyDataSetChanged()
        }

        class EserVH(val binding: ItemYazarKitabiBinding) : RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): EserVH {
            val b = ItemYazarKitabiBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return EserVH(b)
        }

        override fun onBindViewHolder(holder: EserVH, position: Int) {
            val kitap = liste[position]
            val ctx = holder.itemView.context
            val benimki = benimKitabimMi(kitap)

            with(holder.binding) {
                tvBaslik.text = kitap.baslik
                tvYazarKategori.text = "Yazar: ${kitap.yazarAdi}  •  ${kitap.kategori}"
                tvBolumSayisi.text = "${kitap.bolumler.size} Bölüm"
                tvTeklifSayisi.text = if (kitap.teklifler.isEmpty()) {
                    "Henüz Teklif Yok"
                } else {
                    "🔔 ${kitap.teklifler.size} Teklif Var"
                }

                // Yayıncı favori sayısı rozeti
                val favSayisi = kitap.favoriYoneticiIdleri.size
                if (favSayisi > 0) {
                    tvFavoriBilgi.visibility = View.VISIBLE
                    tvFavoriBilgi.text = "♥ $favSayisi Yayıncı Favoriledi"
                } else {
                    tvFavoriBilgi.visibility = View.GONE
                }

                tvOzet.text = kitap.ozet.ifBlank { "Özet girilmemiş." }

                // En güncel teklifi kart üzerinde öne çıkar
                val sonTeklif = kitap.teklifler.firstOrNull()
                if (sonTeklif != null) {
                    cardTeklifOzeti.visibility = View.VISIBLE
                    val fiyatStr = String.format(trLocale, "%,.2f ₺", sonTeklif.teklifFiyat)
                    tvSonTeklifBaslik.text = "Talip: ${sonTeklif.magazaAdi.ifBlank { sonTeklif.yoneticiAdi }} • $fiyatStr (${sonTeklif.durum})"
                    tvSonTeklifDetay.text = sonTeklif.mesaj
                    tvBildirimIpucu.visibility = if (!adminModu && benimki) View.VISIBLE else View.GONE
                } else if (!adminModu && benimki && favSayisi > 0) {
                    cardTeklifOzeti.visibility = View.VISIBLE
                    tvSonTeklifBaslik.text = "♥ $favSayisi yönetici kitabınızı favoriledi!"
                    tvSonTeklifDetay.text = "Yöneticiler fiyat teklifi gönderdiğinde burada bildirim alacaksınız."
                    tvBildirimIpucu.visibility = View.VISIBLE
                } else {
                    cardTeklifOzeti.visibility = View.GONE
                    tvBildirimIpucu.visibility = View.GONE
                }

                // Her kitap için Sesli Dinle / Durdur butonu (TTS)
                val buOkunuyor = okunanKitapId == kitap.id
                btnSesliDinle.text = if (buOkunuyor) "⏹ Durdur" else "🔊 Dinle"
                btnSesliDinle.setOnClickListener { onSesliDinle(kitap) }

                // Yönetici favori kalp butonu
                if (adminModu) {
                    val favoride = kitap.favoriYoneticiIdleri.contains(aktifUid)
                    btnFavori.visibility = View.VISIBLE
                    btnFavori.text = if (favoride) "♥" else "♡"
                    btnFavori.setTextColor(
                        ContextCompat.getColor(ctx, if (favoride) R.color.danger else R.color.text_secondary)
                    )
                    btnFavori.setOnClickListener { onFavoriToggle(kitap) }
                } else {
                    btnFavori.visibility = View.GONE
                }

                // Kartın üstüne tıklayınca: yazar ise bildirim/teklifler açılır, değilse bölümler okunur
                root.setOnClickListener { onKartTikla(kitap) }
                btnBolumOku.setOnClickListener { onOku(kitap) }

                if (adminModu) {
                    btnTalibim.visibility = View.VISIBLE
                    btnBolumEkle.visibility = View.GONE
                    llKullaniciAltButonlar.visibility = View.GONE
                    btnTalibim.setOnClickListener { onTeklifVer(kitap) }
                } else {
                    btnTalibim.visibility = View.GONE
                    if (benimki) {
                        btnBolumEkle.visibility = View.VISIBLE
                        llKullaniciAltButonlar.visibility = View.VISIBLE
                        btnBolumEkle.setOnClickListener { onBolumEkle(kitap) }
                        btnTeklifleriGor.text = "🔔 Bildirimler & Teklifler (${kitap.teklifler.size})"
                        btnTeklifleriGor.setOnClickListener { onTeklifleriGor(kitap) }
                        btnKitapSil.setOnClickListener { onSil(kitap) }
                    } else {
                        btnBolumEkle.visibility = View.GONE
                        llKullaniciAltButonlar.visibility = View.GONE
                    }
                }
            }
        }

        override fun getItemCount(): Int = liste.size
    }
}
