package com.ezanvakti.app

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.time.LocalDate
import java.util.Locale

class MainActivity : Activity() {

    private lateinit var yerTv: TextView
    private lateinit var vakitlerTv: TextView
    private lateinit var sonrakiTv: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arayuz()
        izinIste()
        Updater.kontrol(this, sessiz = true)
    }

    override fun onResume() {
        super.onResume()
        yenile()
    }

    // ---------- Arayüz ----------

    private fun arayuz() {
        val d = resources.displayMetrics.density
        val kutu = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding((20 * d).toInt(), (20 * d).toInt(), (20 * d).toInt(), (20 * d).toInt())
        }
        kutu.addView(TextView(this).apply {
            text = "Ezan Vakti"
            textSize = 26f
            setPadding(0, 0, 0, (12 * d).toInt())
        })
        yerTv = TextView(this).apply { textSize = 18f }
        vakitlerTv = TextView(this).apply {
            textSize = 22f
            typeface = android.graphics.Typeface.MONOSPACE
            setPadding(0, (16 * d).toInt(), 0, (16 * d).toInt())
        }
        sonrakiTv = TextView(this).apply { textSize = 16f }
        kutu.addView(yerTv)
        kutu.addView(vakitlerTv)
        kutu.addView(sonrakiTv)

        fun dugme(yazi: String, is_: () -> Unit) = kutu.addView(Button(this).apply {
            text = yazi
            setOnClickListener { is_() }
        })
        dugme("Konumu güncelle") { konumAl() }
        dugme("Ezanı dene") { AdhanService.baslat(this, "Deneme") }
        dugme("Ezanı durdur") { AdhanService.durdur(this) }
        dugme("Pil kısıtlamasını kapat") {
            startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
        if (BuildConfig.GUNCELLEYICI) {
            dugme("Güncellemeleri kontrol et") { Updater.kontrol(this, sessiz = false) }
        }

        kutu.addView(TextView(this).apply {
            text = "Sürüm ${BuildConfig.VERSION_NAME}"
            gravity = Gravity.CENTER
            setPadding(0, (16 * d).toInt(), 0, 0)
        })
        val kaydirma = ScrollView(this).apply { addView(kutu) }
        // Android 15+ uygulamayı tam ekran çizer; durum çubuğu ve alt çubuk kadar boşluk bırak.
        ViewCompat.setOnApplyWindowInsetsListener(kaydirma) { v, insets ->
            val b = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(b.left, b.top, b.right, b.bottom)
            insets
        }
        setContentView(kaydirma)
    }

    private fun yenile() {
        val yer = Prefs.yer(this)
        yerTv.text = if (Prefs.lat(this) == null) "Konum henüz alınmadı" else "📍 $yer"
        Thread {
            val bugun = PrayerTimes.gun(this, LocalDate.now())
            Scheduler.planla(this)
            runOnUiThread {
                vakitlerTv.text = bugun?.joinToString("\n") { "${it.ad.padEnd(7)} ${it.saat}" }
                    ?: if (Prefs.lat(this) == null) "" else "Vakitler alınamadı (internet?)"
                val s = Prefs.sonraki(this)
                sonrakiTv.text = if (s.isBlank()) "" else "Sonraki ezan: $s"
            }
        }.start()
        tamZamanliIzinKontrol()
    }

    // ---------- İzinler ----------

    private fun izinIste() {
        val istenen = mutableListOf(Manifest.permission.ACCESS_COARSE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) istenen += Manifest.permission.POST_NOTIFICATIONS
        val eksik = istenen.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (eksik.isNotEmpty()) requestPermissions(eksik.toTypedArray(), 1)
        else if (Prefs.lat(this) == null) konumAl()
    }

    override fun onRequestPermissionsResult(rc: Int, izinler: Array<out String>, sonuc: IntArray) {
        super.onRequestPermissionsResult(rc, izinler, sonuc)
        if (konumIzniVar() && Prefs.lat(this) == null) konumAl()
    }

    private fun konumIzniVar() =
        checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private var exactSoruldu = false
    private fun tamZamanliIzinKontrol() {
        if (Build.VERSION.SDK_INT < 31 || Scheduler.tamZamanliIzinVar(this) || exactSoruldu) return
        exactSoruldu = true
        AlertDialog.Builder(this)
            .setTitle("Alarm izni")
            .setMessage("Ezanın tam vaktinde okunması için \"Alarm ve hatırlatıcılar\" iznini açın.")
            .setPositiveButton("Ayarları aç") { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName"))
                )
            }
            .setNegativeButton("Sonra", null)
            .show()
    }

    // ---------- Konum ----------

    @Suppress("MissingPermission", "DEPRECATION")
    private fun konumAl() {
        if (!konumIzniVar()) { izinIste(); return }
        val lm = getSystemService(LocationManager::class.java)
        val son = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }
        if (son != null) kaydet(son)

        val saglayici = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> {
                if (son == null) Toast.makeText(this, "Telefonun konum servisini açın.", Toast.LENGTH_LONG).show()
                return
            }
        }
        Toast.makeText(this, "Konum alınıyor…", Toast.LENGTH_SHORT).show()
        if (Build.VERSION.SDK_INT >= 30) {
            lm.getCurrentLocation(saglayici, null, mainExecutor) { it?.let(::kaydet) }
        } else {
            lm.requestSingleUpdate(saglayici, LocationListener { kaydet(it) }, mainLooper)
        }
    }

    @Suppress("DEPRECATION")
    private fun kaydet(loc: Location) {
        Thread {
            val yer = try {
                Geocoder(this, Locale("tr", "TR")).getFromLocation(loc.latitude, loc.longitude, 1)
                    ?.firstOrNull()?.let { listOfNotNull(it.subAdminArea, it.adminArea).joinToString(", ") }
            } catch (e: Exception) { null }
                ?: String.format(Locale.US, "%.3f, %.3f", loc.latitude, loc.longitude)
            Prefs.konumKaydet(this, loc.latitude, loc.longitude, yer)
            runOnUiThread { yenile() }
        }.start()
    }
}
