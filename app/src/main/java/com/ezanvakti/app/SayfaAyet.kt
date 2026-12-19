package com.ezanvakti.app

import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun SayfaAyet(d: Durum) {
    SayfaBasligi("Günün Ayeti", "Kur'an-ı Kerim'den bir ayet ve Diyanet meali")

    val a = d.ayet
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
    ) {
        Column(Modifier.padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            if (a == null) {
                Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
                    if (d.ayetYukleniyor) CircularProgressIndicator()
                    else Text("Ayet internete bağlanınca gelecek.", textAlign = TextAlign.Center)
                }
            } else {
                Text(
                    a.arapca,
                    fontSize = 28.sp, lineHeight = 50.sp,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyLarge.copy(textDirection = TextDirection.Rtl),
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.surfaceVariant)
                Text(a.meal, style = MaterialTheme.typography.bodyLarge, fontSize = 18.sp, lineHeight = 28.sp)
                Text(
                    a.kaynak,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Button(
            onClick = { d.yeniAyet() },
            enabled = !d.ayetYukleniyor,
            modifier = Modifier.weight(1f).height(50.dp),
            contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
        ) {
            Icon(Icons.Filled.Refresh, null, Modifier.size(18.dp))
            Text("  Başka ayet")
        }
        OutlinedButton(
            onClick = {
                a ?: return@OutlinedButton
                val metin = "${a.arapca}\n\n${a.meal}\n\n— ${a.kaynak}"
                runCatching {
                    d.act.startActivity(
                        Intent.createChooser(
                            Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, metin),
                            "Ayeti paylaş",
                        )
                    )
                }
            },
            enabled = a != null,
            modifier = Modifier.weight(1f).height(50.dp),
        ) {
            Icon(Icons.Filled.Share, null, Modifier.size(18.dp))
            Text("  Paylaş")
        }
    }

    Text(
        "Her ezandan sonra yeni bir ayet bildirim olarak gelir. Ayarlar'dan kapatabilirsin.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp),
    )
}
