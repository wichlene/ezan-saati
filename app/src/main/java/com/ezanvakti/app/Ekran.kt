@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.ezanvakti.app

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.concurrent.thread

private val TR = Locale("tr", "TR")
private val TARIH = DateTimeFormatter.ofPattern("d MMMM yyyy, EEEE", TR)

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

private enum class Uyari(val baslik: String, val aciklama: String, val dugme: String) {
    KONUM("Konum izni yok", "Vakitlerin bulunduğun yere göre hesaplanması için gerekli.", "İzin ver"),
    BILDIRIM("Bildirimler kapalı", "Ezan ve ayet bildirimleri gelmez.", "Aç"),
    ALARM("Alarm izni kapalı", "Ezan birkaç dakika gecikebilir.", "Aç"),
    PIL("Pil kısıtlaması açık", "Bazı telefonlarda ezan hiç okunmayabilir. \"Kısıtlanmamış\" yapın.", "Ayarla"),
}

private fun uyarilar(c: Context): List<Uyari> = buildList {
    if (!Konum.izinVar(c)) add(Uyari.KONUM)
    if (!NotificationManagerCompat.from(c).areNotificationsEnabled()) add(Uyari.BILDIRIM)
    if (!Scheduler.tamZamanliIzinVar(c)) add(Uyari.ALARM)
    if (!c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)) add(Uyari.PIL)
}

private fun izinListesi() = buildList {
    add(Manifest.permission.ACCESS_COARSE_LOCATION)
    if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
}.toTypedArray()

private fun kalanMetin(ms: Long): String {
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

private fun dosyaAdi(c: Context, uri: Uri): String? = runCatching {
    c.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    }
}.getOrNull()

private fun kaynakMetni(c: Context): String =
    if (PrayerTimes.diyanetten(c)) {
        val il = Prefs.sehirAdi(c)
        val ilce = Prefs.ilceAdi(c)
        "Diyanet resmi vakitleri: " + (if (ilce.isBlank() || Diyanet.sade(ilce) == Diyanet.sade(il)) il else "$il / $ilce") +
            if (Prefs.ilceManuel(c)) " (elle seçildi)" else ""
    } else if (Prefs.lat(c) != null) {
        "Hesaplanan vakitler (Diyanet yöntemi)"
    } else ""

/** İl, sonra ilçe listesi gösterir. bitti(true) = otomatik moda dönüldü. */
private fun ilceSec(act: Activity, bitti: (Boolean) -> Unit) {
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

private fun planlaArkada(c: Context) = guvenliThread { Scheduler.planla(c.applicationContext) }

@Composable
fun AnaEkran(tetik: Int) {
    val c = LocalContext.current
    val act = c as Activity

    var bugun by remember { mutableStateOf<List<Vakit>?>(null) }
    var yarin by remember { mutableStateOf<List<Vakit>?>(null) }
    var hicri by remember { mutableStateOf<String?>(null) }
    var yer by remember { mutableStateOf(Prefs.yer(c)) }
    var yukleniyor by remember { mutableStateOf(false) }
    var konumAliniyor by remember { mutableStateOf(false) }
    var ayet by remember { mutableStateOf(Ayet.oku(Prefs.ayetSon(c)) ?: Ayet.oku(Prefs.ayetHazir(c))) }
    var ayetYukleniyor by remember { mutableStateOf(false) }
    var ayarlar by remember { mutableStateOf(Ayarlar.oku(c)) }
    var uyariListesi by remember { mutableStateOf(uyarilar(c)) }
    var simdi by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var izinSoruldu by remember { mutableStateOf(false) }
    var gun by remember { mutableStateOf(LocalDate.now()) }
    var kaynak by remember { mutableStateOf(kaynakMetni(c)) }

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
                gun = LocalDate.now(); yukleniyor = false
            }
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

    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        uyariListesi = uyarilar(c)
        konumGuncelle(Prefs.lat(c) == null)
    }

    val sesSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                c.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Prefs.sesYaz(c, uri.toString(), dosyaAdi(c, uri) ?: "Seçilen ses")
            ayarlar = Ayarlar.oku(c)
        }
    }

    LaunchedEffect(tetik) {
        uyariListesi = uyarilar(c)
        ayarlar = Ayarlar.oku(c)
        verileriYukle()
        if (Konum.izinVar(c)) konumGuncelle(zorla = Prefs.lat(c) == null)
        else if (!izinSoruldu) { izinSoruldu = true; izinIste.launch(izinListesi()) }
    }

    LaunchedEffect(Unit) {
        while (true) {
            simdi = System.currentTimeMillis()
            if (LocalDate.now() != gun) verileriYukle() // gece yarısı günü yenile
            delay(1000)
        }
    }

    val tumVakitler = (bugun.orEmpty() + yarin.orEmpty())
    val sonraki = tumVakitler.firstOrNull { it.zaman > simdi }
    val simdiki = bugun?.lastOrNull { it.zaman <= simdi }

    fun uyariCoz(u: Uyari) {
        val i = when (u) {
            Uyari.KONUM -> { izinIste.launch(izinListesi()); return }
            Uyari.BILDIRIM -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
            Uyari.ALARM -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}"))
            Uyari.PIL -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        }
        runCatching { c.startActivity(i) }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(WindowInsets.systemBars.asPaddingValues())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // ---------- Başlık ----------
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.LocationOn, null,
                        tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        if (yer.isBlank()) "Konum bekleniyor" else yer,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.weight(1f),
                    )
                    if (konumAliniyor || yukleniyor) {
                        CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(onClick = { konumGuncelle(zorla = true) }) {
                            Icon(Icons.Filled.Refresh, "Konumu yenile")
                        }
                    }
                }
                Text(
                    listOfNotNull(gun.format(TARIH), hicri).joinToString("  •  "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        kaynak,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = {
                        ilceSec(act) { otomatik -> if (otomatik) konumGuncelle(zorla = true) else verileriYukle() }
                    }) { Text("İl / ilçe seç") }
                }
            }

            // ---------- Uyarılar ----------
            uyariListesi.forEach { u ->
                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = if (u == Uyari.PIL) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Row(Modifier.padding(start = 14.dp, end = 6.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Warning, null, Modifier.size(20.dp))
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(u.baslik, fontWeight = FontWeight.SemiBold)
                            Text(u.aciklama, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { uyariCoz(u) }) { Text(u.dugme) }
                    }
                }
            }

            // ---------- Sonraki vakit ----------
            Card(
                shape = RoundedCornerShape(28.dp),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ),
            ) {
                Column(
                    Modifier.fillMaxWidth().padding(vertical = 26.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (sonraki == null) {
                        Text(
                            if (Prefs.lat(c) == null) "Konum alındığında vakitler burada görünecek"
                            else if (yukleniyor) "Vakitler yükleniyor…"
                            else "Vakitler indirilemedi. İnternet bağlantısını kontrol edin.",
                            textAlign = TextAlign.Center,
                        )
                    } else {
                        Text("${sonraki.ad} vaktine", style = MaterialTheme.typography.titleMedium)
                        Text(
                            kalanMetin(sonraki.zaman - simdi),
                            fontSize = 44.sp, fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(vertical = 4.dp),
                        )
                        Text(
                            "${sonraki.ad} ${sonraki.saat}" + if (simdiki != null) "   •   Şu an: ${simdiki.ad}" else "",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }

            // ---------- Günün vakitleri ----------
            bugun?.let { liste ->
                Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                    Column(Modifier.padding(vertical = 6.dp)) {
                        liste.forEachIndexed { i, v ->
                            val siradaki = v == sonraki
                            val ezanVakti = v.ad != PrayerTimes.GUNES
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp)
                                    .background(
                                        if (siradaki) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                                        else androidx.compose.ui.graphics.Color.Transparent,
                                        RoundedCornerShape(14.dp)
                                    )
                                    .padding(horizontal = 12.dp)
                                    .height(54.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    v.ad,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = if (siradaki) FontWeight.Bold else FontWeight.Normal,
                                    color = if (siradaki) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    v.saat,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = if (siradaki) FontWeight.Bold else FontWeight.Medium,
                                    color = if (siradaki) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Spacer(Modifier.width(12.dp))
                                Box(Modifier.width(52.dp), contentAlignment = Alignment.CenterEnd) {
                                    if (ezanVakti) {
                                        Switch(
                                            checked = ayarlar.ezan[v.ad] ?: true,
                                            onCheckedChange = {
                                                Prefs.ezanAcikYaz(c, v.ad, it)
                                                ayarlar = Ayarlar.oku(c)
                                                planlaArkada(c)
                                            },
                                        )
                                    }
                                }
                            }
                            if (i < liste.lastIndex && !siradaki && liste.getOrNull(i + 1) != sonraki) {
                                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                            }
                        }
                    }
                }
                Text(
                    "Anahtar kapalı olan vakitlerde ezan okunmaz.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 6.dp),
                )
            }

            // ---------- Günün ayeti ----------
            Card(
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Günün ayeti", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    val a = ayet
                    if (a == null) {
                        Text(if (ayetYukleniyor) "Yükleniyor…" else "Ayet internete bağlanınca gelecek.")
                    } else {
                        Text(
                            a.arapca,
                            fontSize = 24.sp, lineHeight = 40.sp,
                            textAlign = TextAlign.End,
                            style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(a.meal, style = MaterialTheme.typography.bodyLarge, lineHeight = 24.sp)
                        Text(a.kaynak, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(
                        enabled = !ayetYukleniyor,
                        onClick = {
                            ayetYukleniyor = true
                            guvenliThread {
                                val yeni = Ayetler.getir()
                                act.runOnUiThread {
                                    ayetYukleniyor = false
                                    if (yeni != null) { ayet = yeni; Prefs.ayetSonYaz(c, yeni.json()) }
                                    else Toast.makeText(c, "Ayet alınamadı (internet?)", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        modifier = Modifier.align(Alignment.End),
                    ) { Text("Başka bir ayet") }
                }
            }

            // ---------- Ayarlar ----------
            Text("Ayarlar", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp, top = 6.dp))
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
                Column(Modifier.padding(vertical = 6.dp)) {
                    AyarSatiri("Ezan sesi", if (ayarlar.ses) "Vakit girince ezan okunur" else "Sadece bildirim gelir") {
                        Switch(ayarlar.ses, onCheckedChange = { Prefs.sesAcikYaz(c, it); ayarlar = Ayarlar.oku(c) })
                    }
                    AyarSatiri("Ezandan sonra ayet", "Her ezandan sonra bir ayet bildirimi") {
                        Switch(ayarlar.ayetBildirim, onCheckedChange = { Prefs.ayetBildirimYaz(c, it); ayarlar = Ayarlar.oku(c) })
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Ezan ne zaman başlasın", style = MaterialTheme.typography.bodyLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 1, 2, 3).forEach { dk ->
                                FilterChip(
                                    selected = ayarlar.erken == dk,
                                    onClick = {
                                        Prefs.ezanErkenDkYaz(c, dk)
                                        ayarlar = Ayarlar.oku(c)
                                        planlaArkada(c)
                                    },
                                    label = { Text(if (dk == 0) "Tam vaktinde" else "$dk dk önce") },
                                )
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Text("Vakitten önce hatırlat", style = MaterialTheme.typography.bodyLarge)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(0, 5, 10, 15, 30, 45).forEach { dk ->
                                FilterChip(
                                    selected = ayarlar.dk == dk,
                                    onClick = {
                                        Prefs.hatirlatmaDkYaz(c, dk)
                                        ayarlar = Ayarlar.oku(c)
                                        planlaArkada(c)
                                    },
                                    label = { Text(if (dk == 0) "Kapalı" else "$dk dk") },
                                )
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Ezan sesi dosyası", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            ayarlar.sesAdi ?: "Uygulamadaki ezan sesi çalar",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilledTonalButton(onClick = { sesSec.launch(arrayOf("audio/*")) }) { Text("Kendi sesini seç") }
                            if (ayarlar.sesAdi != null) {
                                TextButton(onClick = { Prefs.sesYaz(c, null, null); ayarlar = Ayarlar.oku(c) }) { Text("Varsayılana dön") }
                            }
                        }
                    }
                    HorizontalDivider(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                    Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { AdhanService.baslat(c, "Deneme") }) { Text("Ezanı dene") }
                        OutlinedButton(onClick = { AdhanService.durdur(c) }) { Text("Durdur") }
                    }
                }
            }

            // ---------- Alt bilgi ----------
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (BuildConfig.GUNCELLEYICI) {
                    TextButton(onClick = { Updater.kontrol(act, sessiz = false) }) { Text("Güncellemeleri kontrol et") }
                }
                Text(
                    "Ezan Saati • Sürüm ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Ezan sesi: Atcovi, Wikimedia Commons",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    "Meal: Diyanet İşleri Başkanlığı",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun AyarSatiri(baslik: String, aciklama: String, sag: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(baslik, style = MaterialTheme.typography.bodyLarge)
            Text(aciklama, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        sag()
    }
}
