@file:OptIn(ExperimentalMaterial3Api::class)

package com.ezanvakti.app

import android.app.Activity
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.time.LocalDate

enum class Sekme(val ad: String) { VAKITLER("Vakitler"), KIBLE("Kıble"), AYET("Ayet"), IMSAKIYE("İmsakiye"), AYARLAR("Ayarlar") }

@Composable
fun AnaEkran(tetik: Int) {
    val act = LocalContext.current as Activity
    val d = remember { Durum(act) }
    var sekmeNo by rememberSaveable { mutableIntStateOf(0) }
    val sekme = Sekme.entries[sekmeNo]
    var izinSoruldu by rememberSaveable { mutableStateOf(false) }

    val izinIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        d.uyariYenile()
        d.konumGuncelle(Prefs.lat(act) == null)
    }
    val arkaPlanKonumIste = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        d.uyariYenile()
        if (it) guvenliThread { if (Konum.arkaPlandaKontrol(act)) act.runOnUiThread { d.verileriYukle() } }
    }
    val sesSec = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching { act.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
            Prefs.sesYaz(act, uri.toString(), dosyaAdi(act, uri) ?: "Seçilen ses")
            d.ayarYenile()
        }
    }

    LaunchedEffect(tetik) {
        d.uyariYenile()
        d.ayarYenile()
        d.verileriYukle()
        if (Konum.izinVar(act)) d.konumGuncelle(zorla = Prefs.lat(act) == null)
        else if (!izinSoruldu) { izinSoruldu = true; izinIste.launch(izinListesi()) }
    }
    LaunchedEffect(Unit) {
        while (true) {
            d.simdi = System.currentTimeMillis()
            if (LocalDate.now() != d.gun) d.verileriYukle() // gece yarısı
            delay(1000)
        }
    }

    BackHandler(enabled = sekme != Sekme.VAKITLER) { sekmeNo = 0 }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                Sekme.entries.forEach { s ->
                    NavigationBarItem(
                        selected = s == sekme,
                        onClick = { sekmeNo = s.ordinal },
                        icon = {
                            when (s) {
                                Sekme.VAKITLER -> Icon(Icons.Filled.Home, null)
                                Sekme.KIBLE -> Icon(painterResource(R.drawable.ic_kible), null, Modifier.size(24.dp))
                                Sekme.AYET -> Icon(painterResource(R.drawable.ic_bildirim), null, Modifier.size(24.dp))
                                Sekme.IMSAKIYE -> Icon(Icons.Filled.DateRange, null)
                                Sekme.AYARLAR -> Icon(Icons.Filled.Settings, null)
                            }
                        },
                        label = { Text(s.ad) },
                    )
                }
            }
        },
    ) { ic ->
        val alan = Modifier.fillMaxSize().padding(ic)
        when (sekme) {
            Sekme.VAKITLER -> Kaydirilabilir(alan) {
                SayfaVakitler(d, ayaraGit = { sekmeNo = Sekme.AYARLAR.ordinal })
            }
            Sekme.KIBLE -> Kaydirilabilir(alan) { SayfaKible(d) }
            Sekme.AYET -> Kaydirilabilir(alan) { SayfaAyet(d) }
            Sekme.IMSAKIYE -> SayfaImsakiye(d, alan)
            Sekme.AYARLAR -> Kaydirilabilir(alan) {
                SayfaAyarlar(
                    d,
                    konumIzniIste = { izinIste.launch(izinListesi()) },
                    arkaPlanKonumIste = {
                        if (android.os.Build.VERSION.SDK_INT >= 29) {
                            arkaPlanKonumIste.launch(android.Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                        }
                    },
                    sesSec = { sesSec.launch(arrayOf("audio/*")) },
                )
            }
        }
    }
}

@Composable
fun Kaydirilabilir(modifier: Modifier, icerik: @Composable () -> Unit) {
    Column(
        modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) { icerik() }
}

@Composable
fun SayfaBasligi(baslik: String, alt: String? = null, sag: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(baslik, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (alt != null) {
                Text(alt, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        sag()
    }
}
