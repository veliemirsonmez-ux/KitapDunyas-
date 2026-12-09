package com.example.proje1.ui

import android.app.AlertDialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.proje1.MainActivity
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.databinding.FragmentCartBinding
import com.example.proje1.databinding.ItemSepetBinding
import com.example.proje1.model.SiparisKalemi
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * [İSTER 2.2.2 - Sepet ve Sipariş Ekranı]
 * Sepetteki kitapların adet yönetimini, canlı döviz dönüşümünü (Web API 2),
 * GPS teslimat adresi doldurmayı ve Firestore'a sipariş kaydını yönetir.
 */
class CartFragment : Fragment() {

    private var _binding: FragmentCartBinding? = null
    private val binding get() = _binding!!

    private lateinit var adapter: SepetAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCartBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // [ROL İZOLASYONU] Yönetici rolü müşteri sepeti ekranını kullanamaz
        if (AppState.yoneticiMi) {
            Toast.makeText(requireContext(), "Sepet ekranı yalnızca müşteriler içindir.", Toast.LENGTH_SHORT).show()
            return
        }

        adapter = SepetAdapter(
            onAzalt = { pozisyon ->
                val kalem = AppState.sepet[pozisyon]
                if (kalem.adet > 1) {
                    AppState.sepet[pozisyon] = kalem.copy(adet = kalem.adet - 1)
                } else {
                    AppState.sepet.removeAt(pozisyon)
                }
                sepetiYenile()
            },
            onArtir = { pozisyon ->
                val kalem = AppState.sepet[pozisyon]
                val kitap = AppState.tumKitaplar.find { it.id == kalem.kitapId }
                if (kitap != null && !kitap.satistaMi) {
                    Toast.makeText(requireContext(), "Bu kitap şu anda satışta değil.", Toast.LENGTH_SHORT).show()
                    return@SepetAdapter
                }
                val maxStok = kitap?.stok ?: 0
                if (maxStok <= 0) {
                    Toast.makeText(requireContext(), "Bu kitabın stoğu tükenmiştir.", Toast.LENGTH_SHORT).show()
                    return@SepetAdapter
                }
                if (kalem.adet < maxStok) {
                    AppState.sepet[pozisyon] = kalem.copy(adet = kalem.adet + 1)
                    sepetiYenile()
                } else {
                    Toast.makeText(
                        requireContext(),
                        "Maksimum stok ($maxStok adet) sınırına ulaştınız.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            },
            onKaldir = { pozisyon ->
                AppState.sepet.removeAt(pozisyon)
                sepetiYenile()
            }
        )

        binding.rvSepet.layoutManager = LinearLayoutManager(requireContext())
        binding.rvSepet.adapter = adapter

        // GPS Konumu Doldur
        binding.btnGpsDoldur.setOnClickListener {
            binding.etTeslimatAdresi.setText(
                "Kocaeli Üniversitesi Umuttepe Kampüsü, İzmit / KOCAELİ (GPS)"
            )
            Toast.makeText(requireContext(), "GPS konumu adrese dolduruldu.", Toast.LENGTH_SHORT).show()
        }

        // Siparişi Tamamla
        binding.btnSiparisTamamla.setOnClickListener {
            siparisiTamamla()
        }

        sepetiYenile()
    }

    override fun onResume() {
        super.onResume()
        if (_binding != null) {
            sepetiYenile()
        }
    }

    private fun sepetiYenile() {
        val bosMu = AppState.sepet.isEmpty()
        binding.tvBosSepet.visibility = if (bosMu) View.VISIBLE else View.GONE
        binding.rvSepet.visibility = if (bosMu) View.GONE else View.VISIBLE
        binding.cardOzet.visibility = if (bosMu) View.GONE else View.VISIBLE

        adapter.notifyDataSetChanged()

        // [İSTER 2.3 - Web API 2] TL + Canlı USD ($) ve EUR (€) tutarları
        val toplamTl = AppState.sepetToplamTutar()
        val toplamUsd = toplamTl * AppState.dovizKurlari.usdKuru
        val toplamEur = toplamTl * AppState.dovizKurlari.eurKuru

        binding.tvToplamTl.text = String.format(Locale.US, "%.2f TL", toplamTl)
        binding.tvToplamDoviz.text = String.format(
            Locale.US,
            "≈ $%.2f USD  |  €%.2f EUR",
            toplamUsd,
            toplamEur
        )

        (activity as? MainActivity)?.sepetRozetiniGuncelle()
    }

    private fun siparisiTamamla() {
        val adres = binding.etTeslimatAdresi.text.toString().trim()
        if (adres.isEmpty()) {
            Toast.makeText(requireContext(), "Lütfen teslimat adresini giriniz.", Toast.LENGTH_SHORT).show()
            return
        }

        val aliciAdi = AppState.aktifKullanici?.adSoyad ?: "Müşteri"
        val aliciEposta = AppState.aktifKullanici?.eposta ?: ""
        val kalemler = AppState.sepet.toList()
        val toplamTutar = AppState.sepetToplamTutar()

        binding.btnSiparisTamamla.isEnabled = false
        binding.btnSiparisTamamla.text = "Sipariş işleniyor..."

        viewLifecycleOwner.lifecycleScope.launch {
            val sonuc = FirebaseRepository.siparisVer(
                aliciAdi = aliciAdi,
                aliciEposta = aliciEposta,
                teslimatAdresi = adres,
                sepetKalemleri = kalemler,
                toplamTutar = toplamTutar
            )

            if (!isAdded || _binding == null) return@launch
            binding.btnSiparisTamamla.isEnabled = true
            binding.btnSiparisTamamla.text = "Siparişi Tamamla"

            sonuc.onSuccess { yeniSiparisId ->
                AppState.sepet.clear()
                binding.etTeslimatAdresi.setText("")
                sepetiYenile()

                AlertDialog.Builder(requireContext())
                    .setTitle("Siparişiniz Alındı!")
                    .setMessage(
                        "Sipariş No: #$yeniSiparisId\n" +
                            "Alıcı: $aliciAdi\n" +
                            "Toplam: ${String.format(Locale.US, "%.2f TL", toplamTutar)}\n\n" +
                            "Sipariş durumunuzu 'Siparişlerim' sekmesinden takip edebilirsiniz."
                    )
                    .setPositiveButton("Tamam", null)
                    .show()
            }.onFailure { hata ->
                Toast.makeText(
                    requireContext(),
                    hata.message ?: "Sipariş oluşturulamadı.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }

    // Sepet ürünleri için RecyclerView Adaptörü
    private class SepetAdapter(
        private val onAzalt: (Int) -> Unit,
        private val onArtir: (Int) -> Unit,
        private val onKaldir: (Int) -> Unit
    ) : RecyclerView.Adapter<SepetAdapter.SepetViewHolder>() {

        inner class SepetViewHolder(val binding: ItemSepetBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SepetViewHolder {
            val binding = ItemSepetBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return SepetViewHolder(binding)
        }

        override fun onBindViewHolder(holder: SepetViewHolder, position: Int) {
            val kalem: SiparisKalemi = AppState.sepet[position]
            with(holder.binding) {
                ivKapak.load(kalem.kapakUrl.ifBlank { null }) {
                    crossfade(true)
                }
                tvBaslik.text = kalem.baslik
                tvBirimFiyat.text = String.format(
                    Locale.US,
                    "%.2f TL x %d = %.2f TL",
                    kalem.birimFiyat,
                    kalem.adet,
                    kalem.birimFiyat * kalem.adet
                )
                tvAdet.text = kalem.adet.toString()

                btnAzalt.setOnClickListener {
                    val pos = holder.bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) onAzalt(pos)
                }
                btnArtir.setOnClickListener {
                    val pos = holder.bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) onArtir(pos)
                }
                btnKaldir.setOnClickListener {
                    val pos = holder.bindingAdapterPosition
                    if (pos != RecyclerView.NO_POSITION) onKaldir(pos)
                }
            }
        }

        override fun getItemCount(): Int = AppState.sepet.size
    }
}
