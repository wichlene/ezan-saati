@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.ezanvakti.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun SayfaVakitler(d: Durum, ayaraGit: () -> Unit, ayeteGit: () -> Unit) {
    val bugun = d.bugun
    val tum = bugun.orEmpty() + d.yarin.orEmpty()
    val sonraki = tum.firstOrNull { it.zaman > d.simdi }
    val onceki = tum.lastOrNull { it.zaman <= d.simdi }
    val simdiki = bugun?.lastOrNull { it.zaman <= d.simdi }
    val sonrakiYarin = sonraki != null &&
        Instant.ofEpochMilli(sonraki.zaman).atZone(ZoneId.systemDefault()).toLocalDate() != LocalDate.now()

    // ---------- Konum ve tarih ----------
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(Icons.Filled.LocationOn, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(6.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (d.yer.isBlank()) "Konum bekleniyor" else d.yer,
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                listOfNotNull(d.gun.format(TARIH), d.hicri).joinToString("  •  "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (d.konumAliniyor || d.yukleniyor) {
            CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
        } else {
            IconButton(onClick = { d.konumGuncelle(zorla = true) }) { Icon(Icons.Filled.Refresh, "Konumu yenile") }
        }
    }

    // ---------- Eksik ayar uyarısı (tek satır) ----------
    if (d.uyariListesi.isNotEmpty()) {
        val ciddi = d.uyariListesi.any { it != Uyari.PIL }
        Card(
            onClick = ayaraGit,
            colors = CardDefaults.cardColors(
                containerColor = if (ciddi) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer
            ),
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Warning, null, Modifier.size(18.dp))
                Spacer(Modifier.width(10.dp))
                Text(
                    "Ezanın kaçmaması için ${d.uyariListesi.size} ayar gerekli",
                    style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Text("Düzelt ›", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
    }

    // ---------- Sıradaki vakit ----------
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF00897B), Color(0xFF00574B))))
            .padding(horizontal = 22.dp, vertical = 24.dp),
    ) {
        val beyaz = Color.White
        if (sonraki == null) {
            Text(
                when {
                    Prefs.lat(d.c) == null && Prefs.ilceId(d.c) == null -> "Konum alındığında vakitler burada görünecek"
                    d.yukleniyor -> "Vakitler yükleniyor…"
                    else -> "Vakitler indirilemedi. İnternet bağlantısını kontrol edin."
                },
                color = beyaz, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth(),
            )
        } else {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    (if (sonrakiYarin) "Yarın " else "") + "${sonraki.ad} vaktine kalan",
                    color = beyaz.copy(alpha = 0.85f), style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    kalanSaat(sonraki.zaman - d.simdi),
                    color = beyaz, fontSize = 52.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp,
                )
                if (onceki != null) {
                    val oran = ((d.simdi - onceki.zaman).toFloat() / (sonraki.zaman - onceki.zaman)).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { oran },
                        color = beyaz, trackColor = beyaz.copy(alpha = 0.25f),
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
                    )
                }
                Row(Modifier.fillMaxWidth().padding(top = 10.dp)) {
                    Text(
                        if (simdiki != null) "Şu an: ${simdiki.ad}" else "",
                        color = beyaz.copy(alpha = 0.85f), style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        (if (sonrakiYarin) "Yarın " else "") + "${sonraki.ad} ${sonraki.saat}",
                        color = beyaz, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    // ---------- Bugünün vakitleri ----------
    bugun?.let { liste ->
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(vertical = 6.dp)) {
                liste.forEachIndexed { i, v ->
                    val vurgulu = v == sonraki
                    val gecti = v.zaman <= d.simdi && v != simdiki
                    val ezanli = v.ad != PrayerTimes.GUNES
                    val acik = d.ayarlar.ezan[v.ad] ?: true
                    val yaziRengi = when {
                        vurgulu -> MaterialTheme.colorScheme.primary
                        gecti -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                        else -> MaterialTheme.colorScheme.onSurface
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (vurgulu) MaterialTheme.colorScheme.primary.copy(alpha = 0.10f) else Color.Transparent)
                            .padding(start = 14.dp, end = 4.dp)
                            .height(56.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            v.ad, color = yaziRengi,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (vurgulu) FontWeight.Bold else FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            v.saat, color = yaziRengi,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = if (vurgulu) FontWeight.Bold else FontWeight.Medium,
                        )
                        Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                            if (ezanli) {
                                IconButton(onClick = { d.ezanAcKapa(v.ad) }) {
                                    Icon(
                                        Icons.Filled.Notifications,
                                        contentDescription = if (acik) "${v.ad} ezanı açık" else "${v.ad} ezanı kapalı",
                                        tint = if (acik) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.3f),
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                            }
                        }
                    }
                    if (i < liste.lastIndex && !vurgulu && liste[i + 1] != sonraki) {
                        HorizontalDivider(Modifier.padding(horizontal = 22.dp), color = MaterialTheme.colorScheme.surfaceVariant)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                d.kaynak,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Text(
                "Zile dokun: ezanı aç/kapat",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

    // ---------- Günün ayeti (kısa) ----------
    d.ayet?.let { a ->
        Card(
            onClick = ayeteGit,
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer,
                contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            ),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Günün ayeti", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    Text(a.kaynak, style = MaterialTheme.typography.labelSmall)
                }
                Text(a.meal, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                TextButton(onClick = ayeteGit, modifier = Modifier.align(Alignment.End)) { Text("Devamını oku") }
            }
        }
    }
}

/** "09:49:12" ya da "49:12" biçiminde kalan süre. */
fun kalanSaat(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    val sa = s / 3600
    val dk = (s % 3600) / 60
    val sn = s % 60
    return if (sa > 0) "%d:%02d:%02d".format(sa, dk, sn) else "%02d:%02d".format(dk, sn)
}
