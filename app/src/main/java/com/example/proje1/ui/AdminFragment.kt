package com.example.proje1.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import coil.load
import com.example.proje1.R
import com.example.proje1.data.AppState
import com.example.proje1.data.FirebaseRepository
import com.example.proje1.databinding.DialogKitapFormBinding
import com.example.proje1.databinding.DialogKullaniciFormBinding
import com.example.proje1.databinding.FragmentAdminBinding
import com.example.proje1.databinding.ItemAdminKitapBinding
import com.example.proje1.databinding.ItemAdminKullaniciBinding
import com.example.proje1.databinding.ItemAdminSiparisBinding
import com.example.proje1.model.Kitap
import com.example.proje1.model.Kullanici
import com.example.proje1.model.Siparis
import com.google.android.material.tabs.TabLayout
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * [İSTER 2.2.2] Yönetici (Admin) Paneli Ekranı
 * 4 sekmeden oluşur: Kitaplar (CRUD + satış durumu), Kullanıcılar (düzenle/dondur/sil),
 * Siparişler (onaylama) ve Yedek & Tohum (örnek veri yükleme + NoSQL JSON yedeği).
 */
class AdminFragment : Fragment() {

    private var _binding: FragmentAdminBinding? = null
    private val binding get() = _binding!!

    // Canlı Firestore dinleyicileri (onDestroyView içinde temizlenir)
    private var kitapListener: ListenerRegistration? = null
    private var kullaniciListener: ListenerRegistration? = null
    private var siparisListener: ListenerRegistration? = null

    private lateinit var kitapAdapter: AdminKitapAdapter
    private lateinit var kullaniciAdapter: AdminKullaniciAdapter
    private lateinit var siparisAdapter: AdminSiparisAdapter

    private var sonJsonYedek: String = ""
    private var tumAdminKitaplar: List<Kitap> = emptyList()
    private var seciliKitapFiltre: Int = R.id.chipAdminTumu
    private var kitapAramaSorgusu: String = ""

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentAdminBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // [GÜVENLİK - RBAC] Yönetici yetkisi olmayan erişimi engelle
        if (!AppState.yoneticiMi) {
            mesajGoster("Bu ekrana yalnızca yöneticiler erişebilir.")
            parentFragmentManager.popBackStack()
            return
        }
        sekmeleriKur()
        magazaFormunuKur()
        listeleriKur()
        yedekAraclariniKur()
        canliDinleyicileriBaslat()
    }

    private fun sekmeleriKur() {
        val tabLayout = binding.tabLayoutAdmin
        tabLayout.addTab(tabLayout.newTab().setText("Satılık Kitaplar"))
        tabLayout.addTab(tabLayout.newTab().setText("Satış Evim"))
        tabLayout.addTab(tabLayout.newTab().setText("Kullanıcılar"))
        tabLayout.addTab(tabLayout.newTab().setText("Siparişler"))
        tabLayout.addTab(tabLayout.newTab().setText("Yedek & Tohum"))

        tabLayout.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                binding.layoutTabKitaplar.visibility = if (tab.position == 0) View.VISIBLE else View.GONE
                binding.layoutTabMagaza.visibility = if (tab.position == 1) View.VISIBLE else View.GONE
                binding.layoutTabKullanicilar.visibility = if (tab.position == 2) View.VISIBLE else View.GONE
                binding.layoutTabSiparisler.visibility = if (tab.position == 3) View.VISIBLE else View.GONE
                binding.layoutTabYedek.visibility = if (tab.position == 4) View.VISIBLE else View.GONE
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })
    }

    private fun magazaFormunuKur() {
        val aktif = AppState.aktifKullanici
        binding.etMagazaAdi.setText(aktif?.magazaAdi.orEmpty())
        binding.etMagazaKonumu.setText(aktif?.magazaKonumu.orEmpty())
        magazaOnizlemeGuncelle(aktif?.magazaAdi.orEmpty(), aktif?.magazaKonumu.orEmpty())

        binding.btnMagazaGps.setOnClickListener {
            binding.etMagazaKonumu.setText("İzmit Merkez, Kocaeli (GPS)")
            mesajGoster("Konum dolduruldu.")
        }

        binding.btnMagazaKaydet.setOnClickListener {
            val magazaAdi = binding.etMagazaAdi.text?.toString()?.trim().orEmpty()
            val magazaKonumu = binding.etMagazaKonumu.text?.toString()?.trim().orEmpty()
            if (magazaAdi.isBlank()) {
                binding.etMagazaAdi.error = "Satış evi adı zorunludur"
                binding.etMagazaAdi.requestFocus()
                return@setOnClickListener
            }
            if (magazaKonumu.isBlank()) {
                binding.etMagazaKonumu.error = "Satış evi konumu zorunludur"
                binding.etMagazaKonumu.requestFocus()
                return@setOnClickListener
            }

            binding.btnMagazaKaydet.isEnabled = false
            binding.btnMagazaKaydet.text = "Kaydediliyor..."
            viewLifecycleOwner.lifecycleScope.launch {
                val sonuc = FirebaseRepository.magazaBilgileriGuncelle(magazaAdi, magazaKonumu)
                if (_binding == null) return@launch
                binding.btnMagazaKaydet.isEnabled = true
                binding.btnMagazaKaydet.text = "Satış Evi Bilgilerini Kaydet"
                if (sonuc.isSuccess) {
                    magazaOnizlemeGuncelle(magazaAdi, magazaKonumu)
                    mesajGoster("Satış evi bilgileriniz kaydedildi!")
                } else {
                    mesajGoster(sonuc.exceptionOrNull()?.localizedMessage ?: "Bilgiler kaydedilemedi.")
                }
            }
        }
    }

    private fun magazaOnizlemeGuncelle(ad: String, konum: String) {
        binding.tvMagazaOnizleme.text = if (ad.isNotBlank() && konum.isNotBlank()) {
            "Aktif Satış Eviniz:\n$ad\nKonum: $konum"
        } else {
            "Henüz satış evi bilgisi girilmedi. Yukarıdaki alanları doldurup kaydedin."
        }
    }

    private fun listeleriKur() {
        // [İSTER 2.2.2] Kitaplar listesi
        kitapAdapter = AdminKitapAdapter(
            onSatisToggle = { kitap, yeniDurum ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.kitapSatisDurumuDegistir(kitap.id, yeniDurum)
                    if (sonuc.isFailure) {
                        mesajGoster(sonuc.exceptionOrNull()?.localizedMessage ?: "Satış durumu güncellenemedi.")
                        kitapAdapter.notifyDataSetChanged()
                    }
                }
            },
            onDuzenle = { kitap -> kitapFormDialogAc(kitap) },
            onSil = { kitap -> kitapSilOnayDialogAc(kitap) }
        )
        binding.rvAdminKitaplar.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAdminKitaplar.adapter = kitapAdapter
        binding.btnYeniKitapEkle.setOnClickListener { kitapFormDialogAc(null) }

        binding.etAdminKitapAra.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                kitapAramaSorgusu = s?.toString()?.trim().orEmpty()
                adminKitapListesiniFiltrele()
            }
            override fun afterTextChanged(s: Editable?) = Unit
        })

        binding.chipGroupAdminKitap.setOnCheckedStateChangeListener { _, checkedIds ->
            seciliKitapFiltre = checkedIds.firstOrNull() ?: R.id.chipAdminTumu
            adminKitapListesiniFiltrele()
        }

        // [İSTER 2.2.2] Kullanıcılar listesi
        kullaniciAdapter = AdminKullaniciAdapter(
            onDuzenle = { kullanici -> kullaniciFormDialogAc(kullanici) },
            onDurumToggle = { kullanici ->
                if (kullanici.uid == AppState.aktifKullanici?.uid) {
                    mesajGoster("Kendi yönetici hesabınızı buradan donduramazsınız.")
                    return@AdminKullaniciAdapter
                }
                val yeniAktiflik = !kullanici.aktifMi
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.kullaniciDurumToggle(kullanici.uid, yeniAktiflik)
                    if (sonuc.isSuccess) {
                        mesajGoster(if (yeniAktiflik) "Hesap aktifleştirildi." else "Hesap donduruldu.")
                    } else {
                        mesajGoster("Kullanıcı durumu güncellenemedi.")
                    }
                }
            },
            onSil = { kullanici -> kullaniciSilOnayDialogAc(kullanici) }
        )
        binding.rvAdminKullanicilar.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAdminKullanicilar.adapter = kullaniciAdapter

        // [İSTER 2.2.2] Siparişler listesi
        siparisAdapter = AdminSiparisAdapter(
            onOnayla = { siparis ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.siparisDurumGuncelle(siparis.id, "Onaylandı")
                    if (sonuc.isSuccess) {
                        mesajGoster("Sipariş onaylandı.")
                    } else {
                        mesajGoster("Sipariş onaylanamadı.")
                    }
                }
            }
        )
        binding.rvAdminSiparisler.layoutManager = LinearLayoutManager(requireContext())
        binding.rvAdminSiparisler.adapter = siparisAdapter
    }

    private fun yedekAraclariniKur() {
        // [İSTER 2.3] Örnek veri tohumlama (12 Kitap, 10 Kullanıcı)
        binding.btnOrnekVeriYukle.setOnClickListener {
            binding.btnOrnekVeriYukle.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                val sonuc = FirebaseRepository.ornekVerileriYukle()
                binding.btnOrnekVeriYukle.isEnabled = true
                if (sonuc.isSuccess) {
                    val eklenen = sonuc.getOrDefault(0)
                    mesajGoster("Örnek veriler yüklendi ($eklenen kayıt).")
                } else {
                    mesajGoster(sonuc.exceptionOrNull()?.localizedMessage ?: "Örnek veriler yüklenemedi.")
                }
            }
        }

        // [İSTER 2.3] NoSQL JSON yedeği oluşturma
        binding.btnJsonYedekUret.setOnClickListener {
            binding.btnJsonYedekUret.isEnabled = false
            viewLifecycleOwner.lifecycleScope.launch {
                try {
                    val json = FirebaseRepository.veritabaniYedegiJsonUret()
                    sonJsonYedek = json
                    binding.tvJsonYedek.text = json
                    mesajGoster("NoSQL JSON yedeği oluşturuldu.")
                } catch (e: Exception) {
                    mesajGoster(e.localizedMessage ?: "Yedek üretilemedi.")
                } finally {
                    binding.btnJsonYedekUret.isEnabled = true
                }
            }
        }

        // JSON yedeğini panoya kopyalama
        binding.btnJsonKopyala.setOnClickListener {
            if (sonJsonYedek.isBlank()) {
                mesajGoster("Önce JSON yedeği oluşturun.")
                return@setOnClickListener
            }
            val pano = requireContext().getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            pano.setPrimaryClip(ClipData.newPlainText("NoSQL JSON Yedek", sonJsonYedek))
            mesajGoster("JSON yedeği panoya kopyalandı.")
        }
    }

    private fun canliDinleyicileriBaslat() {
        kitapListener = FirebaseRepository.kitaplariCanliDinle(sadeceSatistakiler = false) { liste ->
            tumAdminKitaplar = liste
            if (_binding != null) {
                val satistaki = liste.count { it.satistaMi }
                val kritik = liste.count { it.stok <= 5 }
                binding.tvStatSatista.text = "$satistaki / ${liste.size}"
                binding.tvStatKritikStok.text = kritik.toString()
                adminKitapListesiniFiltrele()
            }
        }
        kullaniciListener = FirebaseRepository.kullanicilariCanliDinle { liste ->
            kullaniciAdapter.guncelle(liste)
        }
        siparisListener = FirebaseRepository.tumSiparisleriCanliDinle { liste ->
            siparisAdapter.guncelle(liste)
            if (_binding != null) {
                val bekleyen = liste.count { !it.durum.equals("Onaylandı", ignoreCase = true) }
                val toplamCiro = liste.sumOf { it.toplamTutar }
                binding.tvStatBekleyen.text = bekleyen.toString()
                binding.tvStatCiro.text = String.format(Locale("tr", "TR"), "%.0f ₺", toplamCiro)
            }
        }
    }

    private fun adminKitapListesiniFiltrele() {
        val sorgu = kitapAramaSorgusu.lowercase(Locale.getDefault())
        val filtrelenmis = tumAdminKitaplar.filter { kitap ->
            val filtreUygun = when (seciliKitapFiltre) {
                R.id.chipAdminSatista -> kitap.satistaMi
                R.id.chipAdminPasif -> !kitap.satistaMi
                R.id.chipAdminKritik -> kitap.stok <= 5
                else -> true
            }
            val aramaUygun = sorgu.isEmpty() ||
                kitap.baslik.lowercase(Locale.getDefault()).contains(sorgu) ||
                kitap.yazar.lowercase(Locale.getDefault()).contains(sorgu) ||
                kitap.isbn.lowercase(Locale.getDefault()).contains(sorgu)
            filtreUygun && aramaUygun
        }
        kitapAdapter.guncelle(filtrelenmis)
    }

    // [İSTER 2.2.2] Kitap Ekleme / Düzenleme Dialogu
    private fun kitapFormDialogAc(mevcutKitap: Kitap?) {
        val formBinding = DialogKitapFormBinding.inflate(layoutInflater)

        if (mevcutKitap != null) {
            formBinding.etBaslik.setText(mevcutKitap.baslik)
            formBinding.etYazar.setText(mevcutKitap.yazar)
            formBinding.etFiyat.setText(mevcutKitap.fiyat.toString())
            formBinding.etStok.setText(mevcutKitap.stok.toString())
            formBinding.etSatici.setText(mevcutKitap.saticiAdi)
            formBinding.etKategori.setText(mevcutKitap.kategori)
            formBinding.etKapakUrl.setText(mevcutKitap.kapakUrl)
            formBinding.etAciklama.setText(mevcutKitap.aciklama)
            formBinding.cbSatistaMi.isChecked = mevcutKitap.satistaMi
        } else {
            val varsayilanSatici = AppState.aktifKullanici?.magazaAdi?.ifBlank { null }
                ?: AppState.aktifKullanici?.adSoyad?.ifBlank { null }
                ?: "Emir Kitabevi"
            formBinding.etStok.setText("10")
            formBinding.etSatici.setText(varsayilanSatici)
            formBinding.etKategori.setText("Roman")
            formBinding.cbSatistaMi.isChecked = true
        }

        // [İSTER 2.2.2] Ürün fotoğrafı silme / temizleme
        formBinding.btnFotoTemizle.setOnClickListener {
            formBinding.etKapakUrl.setText("")
            mesajGoster("Kapak fotoğrafı bağlantısı temizlendi.")
        }

        val baslikMetni = if (mevcutKitap == null) "Satmak İçin Kitap Ekle" else "Kitabı Düzenle"
        val dialog = AlertDialog.Builder(requireContext())
            .setTitle(baslikMetni)
            .setView(formBinding.root)
            .setPositiveButton("Satışa Ekle", null)
            .setNegativeButton("İptal", null)
            .create()

        dialog.setOnShowListener {
            val btnKaydet = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            btnKaydet.text = if (mevcutKitap == null) "Satışa Ekle" else "Kaydet"
            btnKaydet.setOnClickListener {
                val baslik = formBinding.etBaslik.text?.toString()?.trim().orEmpty()
                val yazar = formBinding.etYazar.text?.toString()?.trim().orEmpty()
                if (baslik.isBlank()) {
                    formBinding.etBaslik.error = "Kitap başlığı zorunludur"
                    formBinding.etBaslik.requestFocus()
                    return@setOnClickListener
                }
                if (yazar.isBlank()) {
                    formBinding.etYazar.error = "Yazar adı zorunludur"
                    formBinding.etYazar.requestFocus()
                    return@setOnClickListener
                }

                val fiyat = formBinding.etFiyat.text?.toString()?.trim()?.replace(',', '.')?.toDoubleOrNull()
                if (fiyat == null || fiyat <= 0.0) {
                    formBinding.etFiyat.error = "Geçerli bir fiyat girin (örn. 150)"
                    formBinding.etFiyat.requestFocus()
                    return@setOnClickListener
                }
                val stok = formBinding.etStok.text?.toString()?.trim()?.toIntOrNull()
                if (stok == null || stok < 0) {
                    formBinding.etStok.error = "Geçerli bir stok girin (örn. 10)"
                    formBinding.etStok.requestFocus()
                    return@setOnClickListener
                }

                val satici = formBinding.etSatici.text?.toString()?.trim().orEmpty().ifBlank { "Emir Kitabevi" }
                val kategori = formBinding.etKategori.text?.toString()?.trim().orEmpty().ifBlank { "Genel" }
                val kapakUrl = formBinding.etKapakUrl.text?.toString()?.trim().orEmpty()
                val aciklama = formBinding.etAciklama.text?.toString()?.trim().orEmpty()
                // [İSTER 2.2.1] Stok kontrolü: Stok 0 ise satışa açılamaz
                val satistaMi = if (stok <= 0) false else formBinding.cbSatistaMi.isChecked

                val saticiKonumu = mevcutKitap?.saticiKonumu?.ifBlank { null }
                    ?: AppState.aktifKullanici?.magazaKonumu.orEmpty()
                val yeniKitap = (mevcutKitap ?: Kitap()).copy(
                    baslik = baslik,
                    yazar = yazar,
                    fiyat = fiyat,
                    stok = stok,
                    saticiAdi = satici,
                    saticiKonumu = saticiKonumu,
                    kategori = kategori,
                    kapakUrl = kapakUrl,
                    aciklama = aciklama,
                    satistaMi = satistaMi
                )

                btnKaydet.isEnabled = false
                btnKaydet.text = "Kaydediliyor..."
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = if (mevcutKitap == null) {
                        FirebaseRepository.kitapEkle(yeniKitap).map { Unit }
                    } else {
                        FirebaseRepository.kitapGuncelle(yeniKitap)
                    }
                    if (sonuc.isSuccess) {
                        mesajGoster(if (mevcutKitap == null) "'$baslik' satışa eklendi!" else "Kitap güncellendi.")
                        dialog.dismiss()
                    } else {
                        btnKaydet.isEnabled = true
                        btnKaydet.text = if (mevcutKitap == null) "Satışa Ekle" else "Kaydet"
                        mesajGoster(sonuc.exceptionOrNull()?.localizedMessage ?: "Kitap kaydedilemedi.")
                    }
                }
            }
        }
        dialog.show()
    }

    private fun kitapSilOnayDialogAc(kitap: Kitap) {
        AlertDialog.Builder(requireContext())
            .setTitle("Kitabı Sil")
            .setMessage("\"${kitap.baslik}\" kitabını kalıcı olarak silmek istiyor musunuz?")
            .setPositiveButton("Sil") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.kitapSil(kitap.id)
                    mesajGoster(if (sonuc.isSuccess) "Kitap silindi." else "Kitap silinemedi.")
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    // [İSTER 2.2.2] Kullanıcı Düzenleme Dialogu
    private fun kullaniciFormDialogAc(kullanici: Kullanici) {
        val formBinding = DialogKullaniciFormBinding.inflate(layoutInflater)
        formBinding.etKullaniciAdSoyad.setText(kullanici.adSoyad)
        formBinding.etKullaniciEposta.setText(kullanici.eposta)
        if (kullanici.role == "admin") {
            formBinding.rbRolAdmin.isChecked = true
        } else {
            formBinding.rbRolUser.isChecked = true
        }

        AlertDialog.Builder(requireContext())
            .setTitle("Kullanıcıyı Düzenle")
            .setView(formBinding.root)
            .setPositiveButton("Kaydet") { _, _ ->
                val adSoyad = formBinding.etKullaniciAdSoyad.text?.toString()?.trim().orEmpty()
                val eposta = formBinding.etKullaniciEposta.text?.toString()?.trim().orEmpty()
                val rol = if (formBinding.rbRolAdmin.isChecked) "admin" else "user"

                if (adSoyad.isBlank() || eposta.isBlank()) {
                    mesajGoster("Ad soyad ve e-posta boş bırakılamaz.")
                    return@setPositiveButton
                }
                if (kullanici.uid == AppState.aktifKullanici?.uid && rol != "admin") {
                    mesajGoster("Kendi yönetici yetkinizi kaldıramazsınız.")
                    return@setPositiveButton
                }

                val guncelKullanici = kullanici.copy(adSoyad = adSoyad, eposta = eposta, role = rol)
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.kullaniciGuncelle(guncelKullanici)
                    mesajGoster(if (sonuc.isSuccess) "Kullanıcı güncellendi." else "Kullanıcı güncellenemedi.")
                }
            }
            .setNegativeButton("İptal", null)
            .show()
    }

    private fun kullaniciSilOnayDialogAc(kullanici: Kullanici) {
        if (kullanici.uid == AppState.aktifKullanici?.uid) {
            mesajGoster("Kendi yönetici hesabınızı silemezsiniz.")
            return
        }
        AlertDialog.Builder(requireContext())
            .setTitle("Kullanıcıyı Sil")
            .setMessage("\"${kullanici.adSoyad}\" kullanıcısını silmek istiyor musunuz?")
            .setPositiveButton("Sil") { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    val sonuc = FirebaseRepository.kullaniciSil(kullanici.uid)
                    mesajGoster(if (sonuc.isSuccess) "Kullanıcı silindi." else "Kullanıcı silinemedi.")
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
        kitapListener?.remove()
        kullaniciListener?.remove()
        siparisListener?.remove()
        kitapListener = null
        kullaniciListener = null
        siparisListener = null
        _binding = null
    }

    // =========================================================================
    // RecyclerView Adaptörleri (Basit ve okunaklı yapı)
    // =========================================================================

    private class AdminKitapAdapter(
        private val onSatisToggle: (Kitap, Boolean) -> Unit,
        private val onDuzenle: (Kitap) -> Unit,
        private val onSil: (Kitap) -> Unit
    ) : RecyclerView.Adapter<AdminKitapAdapter.KitapVH>() {

        private var liste: List<Kitap> = emptyList()

        fun guncelle(yeniListe: List<Kitap>) {
            liste = yeniListe
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): KitapVH {
            val b = ItemAdminKitapBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return KitapVH(b)
        }

        override fun onBindViewHolder(holder: KitapVH, position: Int) {
            val kitap = liste[position]
            with(holder.binding) {
                tvBaslik.text = kitap.baslik
                tvYazar.text = kitap.yazar
                tvFiyatStok.text = String.format(Locale("tr", "TR"), "%.2f TL • Stok: %d", kitap.fiyat, kitap.stok)

                if (kitap.kapakUrl.isNotBlank()) {
                    ivKapak.load(kitap.kapakUrl) {
                        crossfade(true)
                        placeholder(R.drawable.arka_plan_kitap)
                        error(R.drawable.arka_plan_kitap)
                    }
                } else {
                    ivKapak.setImageResource(R.drawable.arka_plan_kitap)
                }

                // RecyclerView geri dönüşümünde yanlış tetiklenmeyi önlemek için dinleyiciyi sıfırla
                swSatista.setOnCheckedChangeListener(null)
                swSatista.isChecked = kitap.satistaMi
                swSatista.text = if (kitap.satistaMi) "Satışta" else "Satış Dışı"
                swSatista.setOnCheckedChangeListener { _, isChecked ->
                    swSatista.text = if (isChecked) "Satışta" else "Satış Dışı"
                    onSatisToggle(kitap, isChecked)
                }

                btnDuzenle.setOnClickListener { onDuzenle(kitap) }
                btnSil.setOnClickListener { onSil(kitap) }
            }
        }

        override fun getItemCount(): Int = liste.size

        class KitapVH(val binding: ItemAdminKitapBinding) : RecyclerView.ViewHolder(binding.root)
    }

    private class AdminKullaniciAdapter(
        private val onDuzenle: (Kullanici) -> Unit,
        private val onDurumToggle: (Kullanici) -> Unit,
        private val onSil: (Kullanici) -> Unit
    ) : RecyclerView.Adapter<AdminKullaniciAdapter.KullaniciVH>() {

        private var liste: List<Kullanici> = emptyList()

        fun guncelle(yeniListe: List<Kullanici>) {
            liste = yeniListe
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): KullaniciVH {
            val b = ItemAdminKullaniciBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return KullaniciVH(b)
        }

        override fun onBindViewHolder(holder: KullaniciVH, position: Int) {
            val kullanici = liste[position]
            val ctx = holder.binding.root.context
            with(holder.binding) {
                tvKullaniciAd.text = kullanici.adSoyad.ifBlank { "İsimsiz Kullanıcı" }
                tvKullaniciEposta.text = kullanici.eposta
                tvKullaniciRol.text = if (kullanici.role == "admin") "Rol: Yönetici" else "Rol: Standart Kullanıcı"

                if (kullanici.aktifMi) {
                    tvDurumRozet.text = "Aktif"
                    tvDurumRozet.setTextColor(ContextCompat.getColor(ctx, R.color.success))
                    cardDurumRozet.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.success_bg))
                    btnKullaniciDurum.text = "Dondur"
                } else {
                    tvDurumRozet.text = "Dondurulmuş"
                    tvDurumRozet.setTextColor(ContextCompat.getColor(ctx, R.color.danger))
                    cardDurumRozet.setCardBackgroundColor(ContextCompat.getColor(ctx, R.color.danger_bg))
                    btnKullaniciDurum.text = "Aç"
                }

                btnKullaniciDuzenle.setOnClickListener { onDuzenle(kullanici) }
                btnKullaniciDurum.setOnClickListener { onDurumToggle(kullanici) }
                btnKullaniciSil.setOnClickListener { onSil(kullanici) }
            }
        }

        override fun getItemCount(): Int = liste.size

        class KullaniciVH(val binding: ItemAdminKullaniciBinding) : RecyclerView.ViewHolder(binding.root)
    }

    private class AdminSiparisAdapter(
        private val onOnayla: (Siparis) -> Unit
    ) : RecyclerView.Adapter<AdminSiparisAdapter.SiparisVH>() {

        private var liste: List<Siparis> = emptyList()

        fun guncelle(yeniListe: List<Siparis>) {
            liste = yeniListe
            notifyDataSetChanged()
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SiparisVH {
            val b = ItemAdminSiparisBinding.inflate(LayoutInflater.from(parent.context), parent, false)
            return SiparisVH(b)
        }

        override fun onBindViewHolder(holder: SiparisVH, position: Int) {
            val siparis = liste[position]
            val ctx = holder.binding.root.context
            with(holder.binding) {
                val kisaId = if (siparis.id.length > 8) siparis.id.take(8) else siparis.id
                tvSiparisId.text = "Sipariş #$kisaId"
                tvAliciBilgi.text = "Alıcı: ${siparis.aliciAdi} (${siparis.aliciEposta})"
                tvAdres.text = "Adres: ${siparis.teslimatAdresi}"

                val ozet = siparis.kalemler.joinToString("\n") { kalem ->
                    "• ${kalem.adet}x ${kalem.baslik} (${String.format(Locale("tr", "TR"), "%.2f TL", kalem.birimFiyat)})"
                }
                tvKalemler.text = ozet.ifBlank { "Ürün bilgisi yok" }
                tvToplamTutar.text = String.format(Locale("tr", "TR"), "Toplam: %.2f TL", siparis.toplamTutar)

                tvSiparisDurum.text = siparis.durum
                val bekliyorMu = siparis.durum == "Bekliyor"
                val bgRenk = if (bekliyorMu) R.color.accent_light else R.color.success_bg
                val txtRenk = if (bekliyorMu) R.color.accent else R.color.success
                cardSiparisDurum.setCardBackgroundColor(ContextCompat.getColor(ctx, bgRenk))
                tvSiparisDurum.setTextColor(ContextCompat.getColor(ctx, txtRenk))

                btnSiparisOnayla.visibility = if (bekliyorMu) View.VISIBLE else View.GONE
                btnSiparisOnayla.setOnClickListener { onOnayla(siparis) }
            }
        }

        override fun getItemCount(): Int = liste.size

        class SiparisVH(val binding: ItemAdminSiparisBinding) : RecyclerView.ViewHolder(binding.root)
    }
}
