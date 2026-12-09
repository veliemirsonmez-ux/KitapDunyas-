package com.example.proje1.ui

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.PopupMenu
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.proje1.BookDetailActivity
import com.example.proje1.MainActivity
import com.example.proje1.R
import com.example.proje1.data.ApiServices
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.databinding.FragmentCatalogBinding
import com.example.proje1.databinding.ItemKitapBinding
import com.example.proje1.model.Kitap
import com.example.proje1.model.Kullanici
import com.google.android.material.chip.Chip
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * [İSTER 2.2.2 - Katalog Ekranı]
 * Kullanıcıların tüm kitapları canlı olarak incelediği, arama ve kategori
 * filtrelemesi yaptığı, kitap detayına geçtiği ve sepete ürün eklediği ekran.
 */
class CatalogFragment : Fragment() {

    private var _binding: FragmentCatalogBinding? = null
    private val binding get() = _binding!!

    private var kitapDinleyici: ListenerRegistration? = null
    private var satisEviDinleyici: ListenerRegistration? = null
    private var tumKitaplar: List<Kitap> = emptyList()
    private var satisEvleri: List<Kullanici> = emptyList()
    private var seciliKategori: String = "Hepsi"
    private var aramaMetni: String = ""
    private var siralamaModu: Int = 0 // 0: Varsayılan, 1: Fiyat Artan, 2: Fiyat Azalan, 3: A-Z

    private lateinit var adapter: KitapAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentCatalogBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // RecyclerView kurulumu
        adapter = KitapAdapter(
            onKartTikla = { kitap ->
                val intent = Intent(requireContext(), BookDetailActivity::class.java)
                intent.putExtra("kitap_id", kitap.id)
                startActivity(intent)
            },
            onSepeteEkle = { kitap ->
                AppState.sepeteEkle(kitap, 1)
                    .onSuccess {
                        (activity as? MainActivity)?.sepetRozetiniGuncelle()
                        Toast.makeText(
                            requireContext(),
                            "'${kitap.baslik}' sepete eklendi.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    .onFailure { hata ->
                        Toast.makeText(
                            requireContext(),
                            hata.message ?: "Bu kitap şu an sepete eklenemiyor.",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
            },
            onFavoriToggle = { kitap ->
                val eklendi = AppState.favoriToggle(kitap.id)
                Toast.makeText(
                    requireContext(),
                    if (eklendi) "'${kitap.baslik}' favorilere eklendi." else "'${kitap.baslik}' favorilerden çıkarıldı.",
                    Toast.LENGTH_SHORT
                ).show()
                listeyiFiltrele()
                viewLifecycleOwner.lifecycleScope.launch {
                    FirebaseRepository.favorileriKaydet(AppState.favoriKitapIdleri.toSet())
                }
            }
        )
        binding.rvKitaplar.layoutManager = LinearLayoutManager(requireContext())
        binding.rvKitaplar.adapter = adapter

        // [BONUS WEB SERVİS] Günün edebi sözünü getir
        viewLifecycleOwner.lifecycleScope.launch {
            val (soz, yazar) = ApiServices.gununEdebiSozuGetir()
            _binding?.let {
                it.tvSozMetin.text = "\"$soz\""
                it.tvSozYazar.text = "— $yazar"
            }
        }

        // Kendi Kitabımı Yaz & Başka Kitaplar hızlı erişim butonları
        binding.btnKendiKitabimiYaz.setOnClickListener {
            (activity as? MainActivity)?.yazarAtolyesiniAc(WriterFragment.SEKME_KENDI_KITAPLARIM)
        }
        binding.btnBaskaKitaplar.setOnClickListener {
            (activity as? MainActivity)?.yazarAtolyesiniAc(WriterFragment.SEKME_BASKA_KITAPLAR)
        }

        // Arama kutusu dinleyicisi (Başlık, yazar veya satıcı adına göre filtreler)
        binding.etArama.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                aramaMetni = s?.toString()?.trim() ?: ""
                listeyiFiltrele()
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        // Kategori çipleri dinleyicisi
        binding.chipGroupKategoriler.setOnCheckedStateChangeListener { group, checkedIds ->
            val seciliId = checkedIds.firstOrNull()
            val chip = seciliId?.let { group.findViewById<Chip>(it) }
            seciliKategori = chip?.text?.toString() ?: "Hepsi"
            listeyiFiltrele()
        }

        // Katalog sıralama menüsü
        binding.btnSirala.setOnClickListener { anchor ->
            PopupMenu(requireContext(), anchor).apply {
                menu.add(0, 0, 0, "Varsayılan")
                menu.add(0, 1, 1, "Fiyat: Düşükten Yükseğe")
                menu.add(0, 2, 2, "Fiyat: Yüksekten Düşüğe")
                menu.add(0, 3, 3, "İsme Göre (A-Z)")
                setOnMenuItemClickListener { item ->
                    siralamaModu = item.itemId
                    binding.btnSirala.text = when (siralamaModu) {
                        1 -> "Fiyat ↑"
                        2 -> "Fiyat ↓"
                        3 -> "A-Z"
                        else -> "Sırala"
                    }
                    listeyiFiltrele()
                    true
                }
                show()
            }
        }

        // [İSTER 2.3] Firestore kitap koleksiyonunu canlı dinle (müşteriye yalnızca satıştaki kitaplar gösterilir)
        kitapDinleyici = FirebaseRepository.kitaplariCanliDinle(sadeceSatistakiler = true) { liste ->
            tumKitaplar = liste
            AppState.tumKitaplar = liste
            if (_binding != null) {
                listeyiFiltrele()
            }
        }

        // Kayıtlı satış evlerini canlı dinle (kullanıcı satış evi arattığında ad + konum göstermek için)
        satisEviDinleyici = FirebaseRepository.kullanicilariCanliDinle { kullanicilar ->
            satisEvleri = kullanicilar.filter { it.magazaAdi.isNotBlank() }
            if (_binding != null && aramaMetni.isNotBlank()) {
                listeyiFiltrele()
            }
        }
    }

    private fun listeyiFiltrele() {
        val sorgu = aramaMetni.lowercase(Locale.getDefault())

        // Eşleşen satış evi kartını güncelle
        val eslesenMagazalar = if (sorgu.length >= 2) {
            satisEvleri.filter {
                it.magazaAdi.lowercase(Locale.getDefault()).contains(sorgu) ||
                    it.magazaKonumu.lowercase(Locale.getDefault()).contains(sorgu)
            }
        } else emptyList()

        val filtrelenmis = tumKitaplar.filter { kitap ->
            val kategoriUygun = when (seciliKategori) {
                "Hepsi" -> true
                "♥ Favorilerim" -> AppState.favoriMi(kitap.id)
                else -> kitap.kategori.equals(seciliKategori, ignoreCase = true)
            }
            val aramaUygun = sorgu.isEmpty() ||
                kitap.baslik.lowercase(Locale.getDefault()).contains(sorgu) ||
                kitap.yazar.lowercase(Locale.getDefault()).contains(sorgu) ||
                kitap.saticiAdi.lowercase(Locale.getDefault()).contains(sorgu) ||
                kitap.saticiKonumu.lowercase(Locale.getDefault()).contains(sorgu)
            kategoriUygun && aramaUygun
        }.let { liste ->
            when (siralamaModu) {
                1 -> liste.sortedBy { it.fiyat }
                2 -> liste.sortedByDescending { it.fiyat }
                3 -> liste.sortedBy { it.baslik.lowercase(Locale.getDefault()) }
                else -> liste
            }
        }

        if (eslesenMagazalar.isNotEmpty()) {
            val ilk = eslesenMagazalar.first()
            val magazaKitapSayisi = tumKitaplar.count {
                it.saticiAdi.equals(ilk.magazaAdi, ignoreCase = true)
            }
            binding.cardSatisEviSonuc.visibility = View.VISIBLE
            binding.tvSatisEviBaslik.text = "Satış Evi: ${ilk.magazaAdi}"
            binding.tvSatisEviKonum.text = buildString {
                if (ilk.magazaKonumu.isNotBlank()) append("Konum: ${ilk.magazaKonumu}")
                if (isNotEmpty()) append("\n")
                append("Satışta $magazaKitapSayisi kitap bulunuyor")
                if (eslesenMagazalar.size > 1) append(" (+${eslesenMagazalar.size - 1} diğer satış evi)")
            }
        } else {
            binding.cardSatisEviSonuc.visibility = View.GONE
        }

        adapter.listeyiGuncelle(filtrelenmis)
        binding.tvBosListe.visibility = if (filtrelenmis.isEmpty() && eslesenMagazalar.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onDestroyView() {
        super.onDestroyView()
        kitapDinleyici?.remove()
        kitapDinleyici = null
        satisEviDinleyici?.remove()
        satisEviDinleyici = null
        _binding = null
    }

    // Katalog listesi için sade RecyclerView Adaptörü
    private class KitapAdapter(
        private val onKartTikla: (Kitap) -> Unit,
        private val onSepeteEkle: (Kitap) -> Unit,
        private val onFavoriToggle: (Kitap) -> Unit
    ) : RecyclerView.Adapter<KitapAdapter.KitapViewHolder>() {

        private var liste: List<Kitap> = emptyList()

        fun listeyiGuncelle(yeniListe: List<Kitap>) {
            liste = yeniListe
            notifyDataSetChanged()
        }

        inner class KitapViewHolder(val binding: ItemKitapBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): KitapViewHolder {
            val binding = ItemKitapBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return KitapViewHolder(binding)
        }

        override fun onBindViewHolder(holder: KitapViewHolder, position: Int) {
            val kitap = liste[position]
            val ctx = holder.itemView.context

            with(holder.binding) {
                ivKapak.load(kitap.kapakUrl.ifBlank { null }) {
                    crossfade(true)
                }
                tvBaslik.text = kitap.baslik
                tvYazar.text = kitap.yazar
                val konumEki = if (kitap.saticiKonumu.isNotBlank()) " (${kitap.saticiKonumu})" else ""
                tvKategoriSatici.text = "${kitap.kategori} • ${kitap.saticiAdi}$konumEki"

                // [İSTER 2.3 - Web API 2] TL ve canlı USD karşılığı
                val usdFiyat = kitap.fiyat * AppState.dovizKurlari.usdKuru
                tvFiyatTl.text = String.format(Locale.US, "%.2f TL", kitap.fiyat)
                tvFiyatUsd.text = String.format(Locale.US, "(≈ $%.2f)", usdFiyat)

                val satinAlinabilir = kitap.satistaMi && kitap.stok > 0
                if (satinAlinabilir) {
                    tvStokDurumu.text = "Stokta: ${kitap.stok} adet"
                    tvStokDurumu.setTextColor(ContextCompat.getColor(ctx, R.color.success))
                } else {
                    tvStokDurumu.text = if (!kitap.satistaMi) "Satış Dışı" else "Stok Tükendi"
                    tvStokDurumu.setTextColor(ContextCompat.getColor(ctx, R.color.danger))
                }

                val favoriMi = AppState.favoriMi(kitap.id)
                btnFavori.text = if (favoriMi) "♥" else "♡"
                btnFavori.setTextColor(
                    ContextCompat.getColor(ctx, if (favoriMi) R.color.danger else R.color.text_secondary)
                )
                btnFavori.setOnClickListener { onFavoriToggle(kitap) }

                btnSepeteEkle.isEnabled = satinAlinabilir
                btnSepeteEkle.setOnClickListener { onSepeteEkle(kitap) }
                root.setOnClickListener { onKartTikla(kitap) }
            }
        }

        override fun getItemCount(): Int = liste.size
    }
}
