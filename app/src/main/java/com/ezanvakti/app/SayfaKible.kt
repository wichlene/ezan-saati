package com.ezanvakti.app

import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.location.Location
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

object Kible {
    private const val KABE_LAT = 21.422487
    private const val KABE_LNG = 39.826206

    /** Kuzeyden saat yönünde kıble açısı (derece). */
    fun aci(lat: Double, lng: Double): Double {
        val p1 = Math.toRadians(lat)
        val p2 = Math.toRadians(KABE_LAT)
        val dl = Math.toRadians(KABE_LNG - lng)
        val y = sin(dl) * cos(p2)
        val x = cos(p1) * sin(p2) - sin(p1) * cos(p2) * cos(dl)
        return (Math.toDegrees(atan2(y, x)) + 360) % 360
    }

    fun mesafeKm(lat: Double, lng: Double): Int {
        val m = FloatArray(1)
        Location.distanceBetween(lat, lng, KABE_LAT, KABE_LNG, m)
        return (m[0] / 1000).roundToInt()
    }
}

/** -180..180 arası en kısa açı farkı. */
private fun aciFarki(hedef: Float, simdiki: Float) = ((hedef - simdiki + 540f) % 360f) - 180f

@Composable
fun SayfaKible(d: Durum) {
    val c = d.c
    val lat = Prefs.lat(c)
    val lng = Prefs.lng(c)

    SayfaBasligi("Kıble", "Telefonu düz tut ya da kamera gibi önüne doğru tut") {
        androidx.compose.material3.TextButton(onClick = { d.konumGuncelle(zorla = true) }) { Text("Konumu yenile") }
    }

    if (lat == null || lng == null) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Kıble yönünü bulmak için konum gerekli.", style = MaterialTheme.typography.bodyLarge)
                Button(onClick = { d.konumGuncelle(zorla = true) }) { Text("Konumu al") }
            }
        }
        return
    }

    // Sekme açılınca konumu yeniden kontrol et (yer değiştiyse kıble açısı güncellenir).
    LaunchedEffect(Unit) { d.konumGuncelle(zorla = false) }

    val kible = remember(lat, lng) { Kible.aci(lat, lng).toFloat() }
    val mesafe = remember(lat, lng) { Kible.mesafeKm(lat, lng) }
    val sapma = remember(lat, lng) {
        GeomagneticField(lat.toFloat(), lng.toFloat(), 0f, System.currentTimeMillis()).declination
    }
    var yon by remember { mutableFloatStateOf(0f) }        // telefonun baktığı yön (gerçek kuzeye göre)
    var veriVar by remember { mutableStateOf(false) }
    var dogruluk by remember { mutableIntStateOf(SensorManager.SENSOR_STATUS_ACCURACY_HIGH) }
    var sensorYok by remember { mutableStateOf(false) }

    DisposableEffect(sapma) {
        val sm = c.getSystemService(SensorManager::class.java)
        val rv = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val ivme = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val manyetik = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val r = FloatArray(9)
        var g: FloatArray? = null
        var m: FloatArray? = null

        // Telefon düzken üst kenarın, dik/eğikken arka kameranın baktığı yön (eğik tutunca kaymaz).
        fun isle() {
            val dik = abs(r[7]) > 0.75f
            val dogu = if (dik) -r[2] else r[1]
            val kuzey = if (dik) -r[5] else r[4]
            val manyetik = Math.toDegrees(atan2(dogu.toDouble(), kuzey.toDouble())).toFloat()
            val hedef = (manyetik + sapma + 720f) % 360f
            yon = if (!veriVar) hedef else (yon + aciFarki(hedef, yon) * 0.15f + 360f) % 360f
            veriVar = true
        }

        val dinleyici = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(r, e.values)
                        isle()
                    }
                    Sensor.TYPE_ACCELEROMETER -> g = e.values.clone()
                    Sensor.TYPE_MAGNETIC_FIELD -> m = e.values.clone()
                }
                if (rv == null) {
                    val gg = g
                    val mm = m
                    if (gg != null && mm != null && SensorManager.getRotationMatrix(r, null, gg, mm)) isle()
                }
            }

            override fun onAccuracyChanged(s: Sensor, a: Int) {
                if (s.type == Sensor.TYPE_MAGNETIC_FIELD) dogruluk = a
            }
        }

        when {
            sm == null -> sensorYok = true
            rv != null -> {
                sm.registerListener(dinleyici, rv, SensorManager.SENSOR_DELAY_UI)
                manyetik?.let { sm.registerListener(dinleyici, it, SensorManager.SENSOR_DELAY_UI) }
            }
            ivme != null && manyetik != null -> {
                sm.registerListener(dinleyici, ivme, SensorManager.SENSOR_DELAY_UI)
                sm.registerListener(dinleyici, manyetik, SensorManager.SENSOR_DELAY_UI)
            }
            else -> sensorYok = true
        }
        onDispose { sm?.unregisterListener(dinleyici) }
    }

    val fark = aciFarki(kible, yon)
    val hizali = veriVar && abs(fark) < 4f
    val titresim = LocalHapticFeedback.current
    LaunchedEffect(hizali) { if (hizali) titresim.performHapticFeedback(HapticFeedbackType.LongPress) }

    // ---------- Yön yazısı ----------
    Text(
        when {
            sensorYok -> "Telefonunda pusula sensörü yok"
            !veriVar -> "Pusula hazırlanıyor…"
            hizali -> "Kıble yönündesin ✓"
            fark > 0 -> "Sağa dön  ${fark.roundToInt()}°"
            else -> "Sola dön  ${(-fark).roundToInt()}°"
        },
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = if (hizali) Color(0xFF2E7D32) else MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )

    // ---------- Pusula ----------
    Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) {
        Pusula(if (sensorYok) 0f else yon, kible, hizali)
    }

    if (!sensorYok && veriVar && dogruluk <= SensorManager.SENSOR_STATUS_ACCURACY_LOW) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
            Text(
                "Pusula hassasiyeti düşük. Telefonu havada birkaç kez 8 çizerek kalibre et; mıknatıs, metal ve elektronik cihazlardan uzak tut.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(14.dp),
            )
        }
    }

    // ---------- Bilgiler ----------
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer)) {
        Column(Modifier.padding(vertical = 6.dp)) {
            BilgiSatiri("Kıble açısı", "${kible.roundToInt()}°  (kuzeyden saat yönünde)")
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            BilgiSatiri("Kâbe'ye uzaklık", String.format(Locale("tr", "TR"), "%,d km", mesafe))
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            BilgiSatiri("Konum", d.yer.ifBlank { "-" })
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.surfaceVariant)
            BilgiSatiri("Koordinat", String.format(Locale.US, "%.4f, %.4f", lat, lng))
        }
    }
    Text(
        "İpucu: Telefonun üst kenarını Kâbe işaretine çevir. Doğru yöne gelince telefon titrer ve yazı yeşil olur.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 6.dp),
    )
}

@Composable
private fun BilgiSatiri(baslik: String, deger: String) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(baslik, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(deger, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun Pusula(yon: Float, kible: Float, hizali: Boolean) {
    val ana = MaterialTheme.colorScheme.primary
    val yazi = MaterialTheme.colorScheme.onSurface
    val zemin = MaterialTheme.colorScheme.surfaceContainer
    val altin = Color(0xFFC9A227)
    val yesil = Color(0xFF2E7D32)
    val kirmizi = Color(0xFFD32F2F)

    Canvas(Modifier.fillMaxSize()) {
        val r = size.minDimension / 2f * 0.86f
        val m = center
        val isaretRengi = if (hizali) yesil else ana

        // Kadran
        drawCircle(zemin, r, m)
        drawCircle(isaretRengi.copy(alpha = if (hizali) 0.9f else 0.25f), r, m, style = Stroke(if (hizali) 6.dp.toPx() else 3.dp.toPx()))

        // Telefonun baktığı yön: üstte sabit üçgen
        val ucgen = Path().apply {
            moveTo(m.x, m.y - r - 4.dp.toPx())
            lineTo(m.x - 12.dp.toPx(), m.y - r - 22.dp.toPx())
            lineTo(m.x + 12.dp.toPx(), m.y - r - 22.dp.toPx())
            close()
        }
        drawPath(ucgen, isaretRengi)

        rotate(-yon, m) {
            // Çentikler
            for (i in 0 until 72) {
                val a = i * 5
                val uzun = when {
                    a % 90 == 0 -> 18.dp.toPx()
                    a % 30 == 0 -> 12.dp.toPx()
                    else -> 6.dp.toPx()
                }
                rotate(a.toFloat(), m) {
                    drawLine(
                        yazi.copy(alpha = if (a % 30 == 0) 0.8f else 0.35f),
                        Offset(m.x, m.y - r + 6.dp.toPx()),
                        Offset(m.x, m.y - r + 6.dp.toPx() + uzun),
                        strokeWidth = if (a % 90 == 0) 3.dp.toPx() else 1.5.dp.toPx(),
                    )
                }
            }
            // Yön harfleri
            val boya = android.graphics.Paint().apply {
                isAntiAlias = true
                textAlign = android.graphics.Paint.Align.CENTER
                textSize = 20.sp.toPx()
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            listOf("K" to 0f, "D" to 90f, "G" to 180f, "B" to 270f).forEach { (harf, a) ->
                rotate(a, m) {
                    boya.color = (if (harf == "K") kirmizi else yazi).toArgb()
                    drawContext.canvas.nativeCanvas.drawText(harf, m.x, m.y - r + 50.dp.toPx(), boya)
                }
            }
            // Kıble çizgisi ve Kâbe
            rotate(kible, m) {
                val uc = Offset(m.x, m.y - r * 0.70f)
                drawLine(altin, m, uc, strokeWidth = 6.dp.toPx(), cap = StrokeCap.Round)
                val k = 30.dp.toPx()
                val sol = Offset(uc.x - k / 2, uc.y - k)
                drawRect(Color(0xFF1C1C1C), sol, Size(k, k))
                drawRect(altin, Offset(sol.x, sol.y + k * 0.22f), Size(k, k * 0.14f))
            }
        }
        drawCircle(isaretRengi, 8.dp.toPx(), m)
    }
}
