package com.ezanvakti.app

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter

private val GUN_AY = DateTimeFormatter.ofPattern("d MMM", TR)
private val GUN_ADI = DateTimeFormatter.ofPattern("EEE", TR)
private val SUTUNLAR = listOf("İmsak", "Güneş", "Öğle", "İkindi", "Akşam", "Yatsı")

@Composable
fun SayfaImsakiye(d: Durum, modifier: Modifier) {
    LaunchedEffect(d.aylik == null) { if (d.aylik == null) d.aylikYukle() }
    val liste = d.aylik

    Column(modifier.padding(horizontal = 12.dp)) {
        Column(Modifier.padding(horizontal = 4.dp, vertical = 12.dp)) {
            SayfaBasligi("İmsakiye", d.kaynak.ifBlank { null })
        }
        // Başlık satırı
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary)
                .padding(vertical = 10.dp, horizontal = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Tarih", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold, modifier = Modifier.width(62.dp))
            SUTUNLAR.forEach {
                Text(it, color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        when {
            liste == null -> Box(Modifier.fillMaxWidth().height(200.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            liste.isEmpty() -> Text(
                "Vakitler alınamadı. Konum veya internet bağlantısını kontrol edin.",
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(24.dp),
            )
            else -> LazyColumn(contentPadding = PaddingValues(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(liste) { (tarih, vakitler) ->
                    val bugun = tarih == LocalDate.now()
                    val cuma = tarih.dayOfWeek.value == 5
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                when {
                                    bugun -> MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                                    cuma -> MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.6f)
                                    else -> Color.Transparent
                                }
                            )
                            .padding(vertical = 9.dp, horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.width(62.dp)) {
                            Text(tarih.format(GUN_AY), style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (bugun) FontWeight.Bold else FontWeight.Medium)
                            Text(tarih.format(GUN_ADI), style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        vakitler.forEach { v ->
                            Text(
                                v.saat,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (bugun) FontWeight.Bold else FontWeight.Normal,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }
        }
    }
}
