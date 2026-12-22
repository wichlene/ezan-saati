@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.ezanvakti.app

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
fun SayfaAyarlar(d: Durum, konumIzniIste: () -> Unit, arkaPlanKonumIste: () -> Unit, sesSec: () -> Unit) {
    val c = d.c
    val a = d.ayarlar

    SayfaBasligi("Ayarlar")

    // ---------- İzinler / sorunlar ----------
    Bolum("Durum")
    Kart {
        if (d.uyariListesi.isEmpty()) {
            Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.CheckCircle, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(12.dp))
                Text("Her şey hazır. Ezanlar vaktinde okunacak.", style = MaterialTheme.typography.bodyLarge)
            }
        } else {
            d.uyariListesi.forEachIndexed { i, u ->
                if (i > 0) Ayirici()
                Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Filled.Warning, null,
                        tint = if (u == Uyari.PIL) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(u.baslik, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        Text(u.aciklama, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = {
                        val i2 = when (u) {
                            Uyari.KONUM -> { konumIzniIste(); null }
                            Uyari.BILDIRIM -> Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName)
                            Uyari.ALARM -> Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${c.packageName}"))
                            Uyari.PIL -> Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        }
                        if (i2 != null) runCatching { c.startActivity(i2) }
                    }) { Text(u.dugme) }
                }
            }
        }
    }

    // ---------- Konum ----------
    Bolum("Konum")
    Kart {
        Satir(
            baslik = d.yer.ifBlank { "Konum alınmadı" },
            aciklama = d.kaynak.ifBlank { "Vakitler konuma göre hesaplanır" },
        ) {
            TextButton(onClick = { d.konumGuncelle(zorla = true) }) { Text("Yenile") }
        }
        if (BuildConfig.GUNCELLEYICI) {
            Ayirici()
            Satir(
                "Seyahatte otomatik güncelle",
                if (d.arkaPlanKonum) "Açık: başka yere gidince vakitler kendiliğinden değişir"
                else "Kapalı: konum sadece uygulama açılınca güncellenir",
            ) {
                Switch(d.arkaPlanKonum, onCheckedChange = { ac ->
                    if (ac) {
                        android.widget.Toast.makeText(c, "Açılan ekranda \"Her zaman izin ver\"i seç", android.widget.Toast.LENGTH_LONG).show()
                        arkaPlanKonumIste()
                    } else {
                        runCatching {
                            c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}")))
                        }
                    }
                })
            }
        }
        Ayirici()
        Satir(
            baslik = "İl / ilçe seç",
            aciklama = if (Prefs.ilceManuel(c)) "Elle seçildi. Otomatiğe dönmek için listeden \"Otomatik\"i seç."
            else "Otomatik bulundu. Yanlışsa elle seçebilirsin.",
            tikla = { d.ilceSecDiyalog() },
        )
    }

    // ---------- Ezan ----------
    Bolum("Ezan")
    Kart {
        Satir("Ezan sesi", if (a.ses) "Vakit girince ezan okunur" else "Sadece bildirim gelir") {
            Switch(a.ses, onCheckedChange = { Prefs.sesAcikYaz(c, it); d.ayarYenile() })
        }
        Ayirici()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Ezanın okunacağı vakitler", style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PrayerTimes.EZAN_VAKITLERI.forEach { v ->
                    FilterChip(
                        selected = a.ezan[v] ?: true,
                        onClick = { d.ezanAcKapa(v) },
                        label = { Text(v) },
                    )
                }
            }
        }
        Ayirici()
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Ezan ne zaman başlasın", style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 1, 2, 3).forEach { dk ->
                    FilterChip(
                        selected = a.erken == dk,
                        onClick = { Prefs.ezanErkenDkYaz(c, dk); d.ayarYenile(); planlaArkada(c) },
                        label = { Text(if (dk == 0) "Tam vaktinde" else "$dk dk önce") },
                    )
                }
            }
        }
        Ayirici()
        Satir("Ezan sesi dosyası", a.sesAdi ?: "Uygulamadaki ezan sesi") {
            if (a.sesAdi != null) {
                TextButton(onClick = { Prefs.sesYaz(c, null, null); d.ayarYenile() }) { Text("Varsayılan") }
            } else {
                TextButton(onClick = sesSec) { Text("Değiştir") }
            }
        }
        Ayirici()
        Row(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(onClick = { AdhanService.baslat(c, "Deneme") }) { Text("Ezanı dene") }
            OutlinedButton(onClick = { AdhanService.durdur(c) }) { Text("Durdur") }
        }
    }

    // ---------- Bildirimler ----------
    Bolum("Bildirimler")
    Kart {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
            Text("Vakitten önce hatırlat", style = MaterialTheme.typography.bodyLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(0, 5, 10, 15, 30, 45).forEach { dk ->
                    FilterChip(
                        selected = a.dk == dk,
                        onClick = { Prefs.hatirlatmaDkYaz(c, dk); d.ayarYenile(); planlaArkada(c) },
                        label = { Text(if (dk == 0) "Kapalı" else "$dk dk") },
                    )
                }
            }
        }
        Ayirici()
        Satir("Ezandan sonra ayet", "Her ezandan sonra bir ayet bildirimi") {
            Switch(a.ayetBildirim, onCheckedChange = { Prefs.ayetBildirimYaz(c, it); d.ayarYenile() })
        }
    }

    // ---------- Ezan günlüğü ----------
    Bolum("Ezan günlüğü")
    Kart {
        var acik by remember { mutableStateOf(false) }
        Satir(
            "Son planlanan ve okunan ezanlar",
            if (d.gunluk.isEmpty()) "Henüz kayıt yok" else d.gunluk.first(),
            tikla = { acik = !acik; d.uyariYenile() },
        ) { Text(if (acik) "Gizle" else "Göster", color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(end = 8.dp)) }
        if (acik) {
            Ayirici()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                d.gunluk.forEach { Kucuk(it) }
            }
        }
    }

    // ---------- Hakkında ----------
    Bolum("Hakkında")
    Kart {
        Satir("Ezan Saati", "Sürüm ${BuildConfig.VERSION_NAME}") {
            if (BuildConfig.GUNCELLEYICI) {
                TextButton(onClick = { Updater.kontrol(d.act, sessiz = false) }) { Text("Güncelle") }
            }
        }
        Ayirici()
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Kucuk("Vakitler: Diyanet İşleri Başkanlığı (ilçe bazında)")
            Kucuk("Meal: Diyanet İşleri Başkanlığı")
            Kucuk("Ezan sesi: Atcovi, Wikimedia Commons")
            if (BuildConfig.GUNCELLEYICI) Kucuk("Güncellemeler otomatik indirilip kurulur.")
        }
    }
    Spacer(Modifier.size(8.dp))
}

@Composable
private fun Bolum(baslik: String) {
    Text(
        baslik.uppercase(TR),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 6.dp, top = 6.dp, bottom = 0.dp),
    )
}

@Composable
private fun Kart(icerik: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(vertical = 4.dp)) { icerik() }
    }
}

@Composable
private fun Ayirici() = HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)

@Composable
private fun Kucuk(metin: String) = Text(metin, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun Satir(
    baslik: String,
    aciklama: String,
    tikla: (() -> Unit)? = null,
    sag: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (tikla != null) Modifier.clickable(onClick = tikla) else Modifier)
            .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(baslik, style = MaterialTheme.typography.bodyLarge)
            Text(aciklama, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        sag()
    }
}
