package com.ezanvakti.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.app.NotificationManagerCompat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.concurrent.thread

val TR = Locale("tr", "TR")
val TARIH = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)

data class Ayarlar(
    val ezan: Map<String, Boolean>,
    val dk: Int,
    val erken: Int,
    val ses: Boolean,
    val sesAdi: String?,
    val ayetBildirim: Boolean,
) {
    companion object {
        fun oku(c: Context) = Ayarlar(
            ezan = PrayerTimes.EZAN_VAKITLERI.associateWith { Prefs.ezanAcik(c, it) },
            dk = Prefs.hatirlatmaDk(c),
            erken = Prefs.ezanErkenDk(c),
            ses = Prefs.sesAcik(c),
            sesAdi = Prefs.sesAdi(c),
            ayetBildirim = Prefs.ayetBildirim(c),
        )
    }
}

enum class Uyari(val baslik: String, val aciklama: String, val dugme: String) {
    KONUM("Konum izni yok", "Vakitlerin bulunduğun yere göre hesaplanması için gerekli.", "İzin ver"),
    BILDIRIM("Bildirimler kapalı", "Ezan ve ayet bildirimleri gelmez.", "Aç"),
    ALARM("Alarm izni kapalı", "Ezan birkaç dakika gecikebilir.", "Aç"),
    PIL("Pil kısıtlaması açık", "Bazı telefonlarda ezan hiç okunmayabilir. \"Kısıtlanmamış\" yapın.", "Ayarla"),
}

fun uyarilar(c: Context): List<Uyari> = buildList {
    if (!Konum.izinVar(c)) add(Uyari.KONUM)
    if (!NotificationManagerCompat.from(c).areNotificationsEnabled()) add(Uyari.BILDIRIM)
    if (!Scheduler.tamZamanliIzinVar(c)) add(Uyari.ALARM)
    if (!c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)) add(Uyari.PIL)
}

fun izinListesi() = buildList {
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

fun kalanMetin(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val sa = s / 3600
    val dk = (s % 3600) / 60
    val sn = s % 60
    return when {
        sa > 0 -> "$sa sa $dk dk"
        dk > 0 -> "$dk dk $sn sn"
        else -> "$sn sn"
    }
}

fun dosyaAdi(c: Context, uri: Uri): String? = runCatching {
    c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull()

fun kaynakMetni(c: Context): String =
    if (PrayerTimes.diyanetten(c)) {
        val il = Prefs.sehirAdi(c)
        val ilce = Prefs.ilceAdi(c)
        "Diyanet resmi vakitleri: " + (if (ilce.isBlank() || Diyanet.sade(ilce) == Diyanet.sade(il)) il else "$il / $ilce") +
            if (Prefs.ilceManuel(c)) " (elle seçildi)" else ""
    } else if (Prefs.lat(c) != null) {
        "Hesaplanan vakitler (Diyanet yöntemi)"
    } else ""

/** İl, sonra ilçe listesi gösterir. bitti(true) = otomatik moda dönüldü. */
fun ilceSec(act: Activity, bitti: (Boolean) -> Unit) {
    Toast.makeText(act, "Liste yükleniyor…", Toast.LENGTH_SHORT).show()
    guvenliThread {
        val sehirler = Diyanet.sehirler(act)
        act.runOnUiThread {
            if (act.isFinishing) return@runOnUiThread
            if (sehirler.isEmpty()) {
                Toast.makeText(act, "Liste alınamadı, internet bağlantısını kontrol edin.", Toast.LENGTH_LONG).show()
                return@runOnUiThread
            }
            val adlar = arrayOf("📍 Otomatik (konumuma göre)") + sehirler.map { it.ad }
            android.app.AlertDialog.Builder(act)
                .setTitle("İl seç")
                .setItems(adlar) { _, i ->
                    if (i == 0) {
                        Prefs.ilceYaz(act, null, null, null, manuel = false)
                        bitti(true)
                        return@setItems
                    }
                    val sehir = sehirler[i - 1]
                    guvenliThread {
                        val ilceler = Diyanet.ilceler(act, sehir.id)
                        act.runOnUiThread {
                            if (ilceler.isEmpty()) {
                                Toast.makeText(act, "İlçe listesi alınamadı.", Toast.LENGTH_LONG).show()
                                return@runOnUiThread
                            }
                            android.app.AlertDialog.Builder(act)
                                .setTitle(sehir.ad)
                                .setItems(ilceler.map { it.ad }.toTypedArray()) { _, j ->
                                    val ilce = ilceler[j]
                                    Prefs.ilceYaz(act, sehir.ad, ilce.id, ilce.ad, manuel = true)
                                    bitti(false)
                                }
                                .show()
                        }
                    }
                }
                .show()
        }
    }
}

/** Arka plan işi; hata olursa uygulamayı çökertmez. */
fun guvenliThread(is_: () -> Unit) = thread {
    try { is_() } catch (e: Throwable) { android.util.Log.e("EzanSaati", "Arka plan hatası", e) }
}

fun planlaArkada(c: Context) = guvenliThread { Scheduler.planla(c.applicationContext) }

/** Ekranların ortak durumu ve işleri. */
class Durum(val act: Activity) {
    val c: Context get() = act

    var bugun by mutableStateOf<List<Vakit>?>(null)
    var yarin by mutableStateOf<List<Vakit>?>(null)
    var hicri by mutableStateOf<String?>(null)
    var yer by mutableStateOf(Prefs.yer(act))
    var kaynak by mutableStateOf(kaynakMetni(act))
    var yukleniyor by mutableStateOf(false)
    var konumAliniyor by mutableStateOf(false)
    var ayet by mutableStateOf(Ayet.oku(Prefs.ayetSon(act)) ?: Ayet.oku(Prefs.ayetHazir(act)))
    var ayetYukleniyor by mutableStateOf(false)
    var ayarlar by mutableStateOf(Ayarlar.oku(act))
    var uyariListesi by mutableStateOf(uyarilar(act))
    var arkaPlanKonum by mutableStateOf(Konum.arkaPlanIzniVar(act))
    var gunluk by mutableStateOf(Prefs.gunluk(act))
    var simdi by mutableLongStateOf(System.currentTimeMillis())
    var gun by mutableStateOf(LocalDate.now())
    var aylik by mutableStateOf<List<Pair<LocalDate, List<Vakit>>>?>(null)
    var aylikYukleniyor by mutableStateOf(false)

    fun ayarYenile() { ayarlar = Ayarlar.oku(c) }
    fun uyariYenile() {
        uyariListesi = uyarilar(c)
        arkaPlanKonum = Konum.arkaPlanIzniVar(c)
        gunluk = Prefs.gunluk(c)
    }

    fun verileriYukle() {
        yukleniyor = true
        guvenliThread {
            val b = PrayerTimes.gun(c, LocalDate.now())
            val y = PrayerTimes.gun(c, LocalDate.now().plusDays(1))
            val h = PrayerTimes.hicri(c, LocalDate.now())
            Scheduler.planla(c)
            val a = ayet ?: Ayetler.getir()?.also { Prefs.ayetSonYaz(c, it.json()) }
            act.runOnUiThread {
                bugun = b; yarin = y; hicri = h; yer = Prefs.yer(c); ayet = a; kaynak = kaynakMetni(c)
                gun = LocalDate.now(); yukleniyor = false; aylik = null
            }
        }
    }

    fun aylikYukle() {
        if (aylikYukleniyor) return
        aylikYukleniyor = true
        guvenliThread {
            val bas = LocalDate.now()
            val liste = mutableListOf<Pair<LocalDate, List<Vakit>>>()
            for (i in 0L until 30L) {
                val t = bas.plusDays(i)
                val g = PrayerTimes.gun(c, t) ?: break
                liste += t to g
            }
            act.runOnUiThread { aylik = liste; aylikYukleniyor = false }
        }
    }

    fun konumGuncelle(zorla: Boolean) {
        if (!Konum.izinVar(c)) return
        if (zorla && !Konum.servisAcik(c)) {
            Toast.makeText(c, "Telefonun konum servisini açın.", Toast.LENGTH_LONG).show()
            return
        }
        konumAliniyor = true
        Konum.al(c) { loc ->
            if (loc == null) {
                konumAliniyor = false
                if (zorla) Toast.makeText(c, "Konum alınamadı, tekrar deneyin.", Toast.LENGTH_LONG).show()
            } else guvenliThread {
                val degisti = Konum.kaydet(c, loc, zorla)
                act.runOnUiThread {
                    konumAliniyor = false
                    if (degisti) verileriYukle()
                }
            }
        }
    }

    fun yeniAyet() {
        if (ayetYukleniyor) return
        ayetYukleniyor = true
        guvenliThread {
            val yeni = Ayetler.getir()
            act.runOnUiThread {
                ayetYukleniyor = false
                if (yeni != null) { ayet = yeni; Prefs.ayetSonYaz(c, yeni.json()) }
                else Toast.makeText(c, "Ayet alınamadı (internet?)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun ezanAcKapa(vakit: String) {
        Prefs.ezanAcikYaz(c, vakit, !(ayarlar.ezan[vakit] ?: true))
        ayarYenile()
        planlaArkada(c)
    }

    fun ilceSecDiyalog() = ilceSec(act) { otomatik -> if (otomatik) konumGuncelle(zorla = true) else verileriYukle() }
}
