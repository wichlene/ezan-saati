package com.ezanvakti.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Looper
import java.util.Locale

object Konum {
    /** Bu kadar metreden fazla uzaklaşılınca vakitler yeni konuma göre yenilenir. */
    private const val ESIK_METRE = 5000f

    fun izinVar(c: Context) =
        c.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** "Her zaman izin ver": uygulama kapalıyken de konum okunabilir. */
    fun arkaPlanIzniVar(c: Context) = Build.VERSION.SDK_INT < 29 ||
        c.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    /**
     * Uygulama kapalıyken (ezan vakitlerinde ve saatte bir) çağrılır.
     * Telefonun bildiği son konuma bakar; 5 km'den fazla uzaklaşıldıysa yeni il/ilçeye geçer.
     * Ağ kullanabilir; ana thread'den çağırmayın.
     */
    @SuppressLint("MissingPermission")
    fun arkaPlandaKontrol(c: Context): Boolean {
        if (!izinVar(c) || !arkaPlanIzniVar(c)) return false
        val lm = c.getSystemService(LocationManager::class.java) ?: return false
        val son = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time } ?: return false
        if (System.currentTimeMillis() - son.time > 6 * 60 * 60_000L) return false // çok eski konum
        val onceki = Prefs.yer(c)
        val degisti = kaydet(c, son, zorla = false)
        if (degisti && Prefs.yer(c) != onceki) Prefs.gunlukYaz(c, "Konum değişti: $onceki → ${Prefs.yer(c)}")
        return degisti
    }

    /** Konum servisi açık mı? */
    fun servisAcik(c: Context): Boolean {
        val lm = c.getSystemService(LocationManager::class.java)
        return lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) ||
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    fun al(c: Context, sonuc: (Location?) -> Unit) {
        if (!izinVar(c)) { sonuc(null); return }
        val lm = c.getSystemService(LocationManager::class.java)
        val son = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER, LocationManager.PASSIVE_PROVIDER)
            .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
            .maxByOrNull { it.time }

        val saglayici = when {
            lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) -> LocationManager.NETWORK_PROVIDER
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) -> LocationManager.GPS_PROVIDER
            else -> { sonuc(son); return }
        }
        // Son bilinen konum yeniyse (30 dk) onu kullan, beklemeye gerek yok.
        if (son != null && System.currentTimeMillis() - son.time < 30 * 60_000L) { sonuc(son); return }

        if (Build.VERSION.SDK_INT >= 30) {
            lm.getCurrentLocation(saglayici, null, c.mainExecutor) { sonuc(it ?: son) }
        } else {
            lm.requestSingleUpdate(saglayici, LocationListener { sonuc(it) }, Looper.getMainLooper())
        }
    }

    /**
     * Konum kayıtlı değilse, zorlanırsa veya eşikten fazla uzaklaşıldıysa kaydeder.
     * Değiştiyse true döner. Ağ kullanır; ana thread'den çağırmayın.
     */
    @Suppress("DEPRECATION")
    fun kaydet(c: Context, loc: Location, zorla: Boolean): Boolean {
        val eskiLat = Prefs.lat(c)
        val eskiLng = Prefs.lng(c)
        if (!zorla && eskiLat != null && eskiLng != null) {
            val m = FloatArray(1)
            Location.distanceBetween(eskiLat, eskiLng, loc.latitude, loc.longitude, m)
            val ilceTamam = Prefs.ilceId(c) != null || Prefs.ilceManuel(c) ||
                (Prefs.ulke(c) != null && Prefs.ulke(c) != "TR")
            if (m[0] < ESIK_METRE && ilceTamam) return false
        }
        val adres = try {
            Geocoder(c, Locale("tr", "TR")).getFromLocation(loc.latitude, loc.longitude, 1)?.firstOrNull()
        } catch (e: Exception) { null }

        val ilce = adres?.subAdminArea ?: adres?.locality
        val il = adres?.adminArea
        val yer = listOfNotNull(ilce, il).distinct().joinToString(", ").ifBlank { null }
            ?: String.format(Locale.US, "%.3f, %.3f", loc.latitude, loc.longitude)
        Prefs.konumKaydet(c, loc.latitude, loc.longitude, yer)
        if (adres != null) Prefs.ulkeYaz(c, adres.countryCode)

        // Türkiye'deysek Diyanet'in ilçe kodunu bul (kullanıcı elle seçmediyse).
        if (!Prefs.ilceManuel(c)) {
            if (adres?.countryCode == "TR") {
                Diyanet.eslestir(c, il, listOfNotNull(adres.subAdminArea, adres.locality, adres.subLocality))
                    ?.let { (sehir, ilceYer) -> Prefs.ilceYaz(c, sehir.ad, ilceYer.id, ilceYer.ad, manuel = false) }
            } else if (adres != null) {
                Prefs.ilceYaz(c, null, null, null, manuel = false)
            }
        }
        return true
    }
}
