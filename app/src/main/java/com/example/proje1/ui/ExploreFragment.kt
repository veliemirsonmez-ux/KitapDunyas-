package com.example.proje1.ui

import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.proje1.MainActivity
import com.example.proje1.data.ApiServices
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.databinding.FragmentExploreBinding
import com.example.proje1.databinding.ItemGoogleKitapBinding
import com.example.proje1.model.GoogleKitap
import com.example.proje1.model.Kitap
import com.google.android.material.chip.Chip
import kotlinx.coroutines.launch

/**
 * [İSTER 2.3 - Web API 1: Google Books & OpenLibrary REST API]
 * Çevrimiçi kitap arama ekranı. Yönetici (admin) kullanıcılar buldukları
 * kitapları tek tıkla Firestore kataloğuna içe aktarabilir.
 */
class ExploreFragment : Fragment() {

    private var _binding: FragmentExploreBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: GoogleKitapAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentExploreBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val adminMi = AppState.yoneticiMi

        adapter = GoogleKitapAdapter(
            adminMi = adminMi,
            onKartTikla = { kitap -> detayDialogGoster(kitap) },
            onIceAktarTikla = { kitap -> iceAktarDialogGoster(kitap) }
        )
        binding.rvGoogleKitaplar.layoutManager = LinearLayoutManager(requireContext())
        binding.rvGoogleKitaplar.adapter = adapter

        // Ara butonu
        binding.btnAra.setOnClickListener {
            val sorgu = binding.etApiArama.text.toString().trim()
            if (sorgu.isNotEmpty()) {
                kitapAra(sorgu)
            } else {
                Toast.makeText(requireContext(), "Lütfen bir arama kelimesi girin.", Toast.LENGTH_SHORT).show()
            }
        }

        // Klavyeden arama tuşuna basıldığında
        binding.etApiArama.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val sorgu = binding.etApiArama.text.toString().trim()
                if (sorgu.isNotEmpty()) kitapAra(sorgu)
                true
            } else {
                false
            }
        }

        // Hızlı arama çipleri
        for (i in 0 until binding.chipGroupHizliArama.childCount) {
            val chip = binding.chipGroupHizliArama.getChildAt(i) as? Chip
            chip?.setOnClickListener {
                val sorgu = chip.text.toString()
                binding.etApiArama.setText(sorgu)
                kitapAra(sorgu)
            }
        }

        // Ekran açıldığında boş kalmaması için varsayılan arama
        binding.etApiArama.setText("Dostoyevski")
        kitapAra("Dostoyevski")
    }

    private fun kitapAra(sorgu: String) {
        binding.progressBar.visibility = View.VISIBLE
        binding.tvBosSonuc.visibility = View.GONE

        viewLifecycleOwner.lifecycleScope.launch {
            val sonuclar = ApiServices.googleKitapAra(sorgu)
            _binding?.let { b ->
                b.progressBar.visibility = View.GONE
                adapter.listeyiGuncelle(sonuclar)
                b.tvBosSonuc.visibility = if (sonuclar.isEmpty()) View.VISIBLE else View.GONE
            }
        }
    }

    private fun detayDialogGoster(kitap: GoogleKitap) {
        val mesaj = buildString {
            appendLine("Yazar: ${kitap.yazarlar}")
            if (kitap.yayinTarihi.isNotBlank()) appendLine("Yayın Yılı: ${kitap.yayinTarihi}")
            if (kitap.sayfaSayisi > 0) appendLine("Sayfa Sayısı: ${kitap.sayfaSayisi}")
            if (kitap.isbn.isNotBlank()) appendLine("ISBN: ${kitap.isbn}")
            appendLine()
            append(kitap.aciklama.ifBlank { "Açıklama bulunmuyor." })
        }

        AlertDialog.Builder(requireContext())
            .setTitle(kitap.baslik)
            .setMessage(mesaj)
            .setPositiveButton("Kapat", null)
            .show()
    }

    /**
     * [İSTER 2.2.1 - Admin Ürün Ekleme]
     * API'den bulunan kitabı fiyat, stok ve kategori bilgileriyle kataloğa ekler.
     */
    private fun iceAktarDialogGoster(googleKitap: GoogleKitap) {
        val ctx = requireContext()
        val container = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 24, 48, 8)
        }

        val etFiyat = EditText(ctx).apply {
            hint = "Satış Fiyatı (TL)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
            setText("150")
        }
        val etStok = EditText(ctx).apply {
            hint = "Stok Adedi"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText("10")
        }
        val etKategori = EditText(ctx).apply {
            hint = "Kategori (ör. Klasik, Roman, Tarih)"
            setText("Klasik")
        }

        container.addView(etFiyat)
        container.addView(etStok)
        container.addView(etKategori)

        val dialog = AlertDialog.Builder(ctx)
            .setTitle("Kataloğa İçe Aktar")
            .setMessage("'${googleKitap.baslik}' kitabını satışa ekle:")
            .setView(container)
            .setNegativeButton("İptal", null)
            .setPositiveButton("Kaydet", null)
            .create()

        dialog.setOnShowListener {
            val btnKaydet = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnKaydet.setOnClickListener {
                val fiyat = etFiyat.text.toString().trim().replace(',', '.').toDoubleOrNull()
                if (fiyat == null || fiyat <= 0.0) {
                    etFiyat.error = "Fiyat 0'dan büyük olmalıdır"
                    etFiyat.requestFocus()
                    return@setOnClickListener
                }
                val stok = etStok.text.toString().trim().toIntOrNull()
                if (stok == null || stok < 0) {
                    etStok.error = "Stok 0 veya pozitif olmalıdır"
                    etStok.requestFocus()
                    return@setOnClickListener
                }
                val kategori = etKategori.text.toString().trim().ifBlank { "Klasik" }

                val yeniKitap = Kitap(
                    baslik = googleKitap.baslik,
                    yazar = googleKitap.yazarlar,
                    fiyat = fiyat,
                    stok = stok,
                    aciklama = googleKitap.aciklama,
                    saticiAdi = AppState.aktifKullanici?.adSoyad ?: "Emir Kitabevi",
                    kategori = kategori,
                    kapakUrl = googleKitap.kapakUrl,
                    satistaMi = stok > 0, // Stok 0 ise satışa açılamaz
                    isbn = googleKitap.isbn,
                    sayfaSayisi = googleKitap.sayfaSayisi
                )

                btnKaydet.isEnabled = false
                btnKaydet.text = "Kaydediliyor..."
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.kitapEkle(yeniKitap)
                    if (!isAdded) return@launch
                    if (sonuc.isSuccess) {
                        Toast.makeText(
                            requireContext(),
                            "'${yeniKitap.baslik}' kataloğa eklendi!",
                            Toast.LENGTH_SHORT
                        ).show()
                        dialog.dismiss()
                        (activity as? MainActivity)?.katalogaGit()
                    } else {
                        btnKaydet.isEnabled = true
                        btnKaydet.text = "Kaydet"
                        Toast.makeText(
                            requireContext(),
                            "Kitap eklenemedi: ${sonuc.exceptionOrNull()?.message}",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        }
        dialog.show()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // API arama sonuçları için RecyclerView Adaptörü
    private class GoogleKitapAdapter(
        private val adminMi: Boolean,
        private val onKartTikla: (GoogleKitap) -> Unit,
        private val onIceAktarTikla: (GoogleKitap) -> Unit
    ) : RecyclerView.Adapter<GoogleKitapAdapter.GoogleKitapViewHolder>() {

        private var liste: List<GoogleKitap> = emptyList()

        fun listeyiGuncelle(yeniListe: List<GoogleKitap>) {
            liste = yeniListe
            notifyDataSetChanged()
        }

        inner class GoogleKitapViewHolder(val binding: ItemGoogleKitapBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): GoogleKitapViewHolder {
            val binding = ItemGoogleKitapBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return GoogleKitapViewHolder(binding)
        }

        override fun onBindViewHolder(holder: GoogleKitapViewHolder, position: Int) {
            val kitap = liste[position]
            with(holder.binding) {
                ivKapak.load(kitap.kapakUrl.ifBlank { null }) {
                    crossfade(true)
                }
                tvBaslik.text = kitap.baslik
                tvYazarlar.text = kitap.yazarlar

                val yil = kitap.yayinTarihi.ifBlank { "Bilinmiyor" }
                val sayfa = if (kitap.sayfaSayisi > 0) "${kitap.sayfaSayisi} sayfa" else "Sayfa bilgisi yok"
                tvYilSayfa.text = "$yil • $sayfa"
                tvAciklama.text = kitap.aciklama

                btnIceAktar.visibility = if (adminMi) View.VISIBLE else View.GONE
                btnIceAktar.setOnClickListener { onIceAktarTikla(kitap) }
                root.setOnClickListener { onKartTikla(kitap) }
            }
        }

        override fun getItemCount(): Int = liste.size
    }
}
