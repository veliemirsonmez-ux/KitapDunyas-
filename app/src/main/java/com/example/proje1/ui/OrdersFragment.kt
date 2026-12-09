package com.example.proje1.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.proje1.R
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.databinding.FragmentOrdersBinding
import com.example.proje1.databinding.ItemSiparisBinding
import com.example.proje1.model.Siparis
import com.google.firebase.firestore.ListenerRegistration
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * [İSTER 2.2.2 - Siparişlerim Ekranı]
 * Oturum açmış kullanıcının sipariş geçmişini ve anlık sipariş durumlarını
 * (Bekliyor / Onaylandı) canlı olarak listeler.
 */
class OrdersFragment : Fragment() {

    private var _binding: FragmentOrdersBinding? = null
    private val binding get() = _binding!!

    private var siparisDinleyici: ListenerRegistration? = null
    private lateinit var adapter: SiparisAdapter

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentOrdersBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // [ROL İZOLASYONU] Müşteri sipariş geçmişi ekranı yalnızca USER rolü içindir
        if (AppState.yoneticiMi) return

        adapter = SiparisAdapter()
        binding.rvSiparisler.layoutManager = LinearLayoutManager(requireContext())
        binding.rvSiparisler.adapter = adapter

        val uid = AppState.aktifKullanici?.uid ?: FirebaseRepository.aktifKullaniciId ?: ""

        // [İSTER 2.3] Kullanıcının siparişlerini canlı dinle
        siparisDinleyici = FirebaseRepository.kullaniciSiparisleriniCanliDinle(uid) { liste ->
            if (_binding == null) return@kullaniciSiparisleriniCanliDinle
            adapter.listeyiGuncelle(liste)
            val bosMu = liste.isEmpty()
            binding.tvBosSiparis.visibility = if (bosMu) View.VISIBLE else View.GONE
            binding.rvSiparisler.visibility = if (bosMu) View.GONE else View.VISIBLE
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        siparisDinleyici?.remove()
        siparisDinleyici = null
        _binding = null
    }

    // Sipariş geçmişi için RecyclerView Adaptörü
    private class SiparisAdapter : RecyclerView.Adapter<SiparisAdapter.SiparisViewHolder>() {

        private var liste: List<Siparis> = emptyList()
        private val tarihFormati = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

        fun listeyiGuncelle(yeniListe: List<Siparis>) {
            liste = yeniListe
            notifyDataSetChanged()
        }

        inner class SiparisViewHolder(val binding: ItemSiparisBinding) :
            RecyclerView.ViewHolder(binding.root)

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SiparisViewHolder {
            val binding = ItemSiparisBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false
            )
            return SiparisViewHolder(binding)
        }

        override fun onBindViewHolder(holder: SiparisViewHolder, position: Int) {
            val siparis = liste[position]
            val ctx = holder.itemView.context

            with(holder.binding) {
                tvSiparisNo.text = "Sipariş #${siparis.id}"
                tvDurum.text = siparis.durum

                // Durum rozeti renklendirmesi (Bekliyor: Amber, Onaylandı: Yeşil)
                when (siparis.durum) {
                    "Onaylandı", "Teslim Edildi" -> {
                        tvDurum.setTextColor(ContextCompat.getColor(ctx, R.color.success))
                        tvDurum.setBackgroundColor(ContextCompat.getColor(ctx, R.color.success_bg))
                    }
                    "Bekliyor" -> {
                        tvDurum.setTextColor(ContextCompat.getColor(ctx, R.color.accent))
                        tvDurum.setBackgroundColor(ContextCompat.getColor(ctx, R.color.accent_light))
                    }
                    else -> {
                        tvDurum.setTextColor(ContextCompat.getColor(ctx, R.color.primary))
                        tvDurum.setBackgroundColor(ContextCompat.getColor(ctx, R.color.primary_light))
                    }
                }

                tvTarih.text = "Tarih: ${tarihFormati.format(Date(siparis.olusturmaTarihi))}"
                tvAdres.text = "Adres: ${siparis.teslimatAdresi}"

                val kalemOzeti = siparis.kalemler.joinToString("\n") { kalem ->
                    "• ${kalem.baslik} (${kalem.adet} adet)"
                }
                tvKalemler.text = kalemOzeti.ifBlank { "Ürün detayı bulunamadı." }

                tvToplamTutar.text = String.format(Locale.US, "Toplam: %.2f TL", siparis.toplamTutar)
            }
        }

        override fun getItemCount(): Int = liste.size
    }
}
