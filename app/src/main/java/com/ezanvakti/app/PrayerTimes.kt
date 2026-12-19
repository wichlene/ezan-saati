package com.ezanvakti.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Locale

data class Vakit(val ad: String, val zaman: Long, val saat: String)

/**
 * Namaz vakitleri: Aladhan API, method=13 (Diyanet İşleri Başkanlığı).
 * Her ay için bir kere indirilir ve telefonda saklanır; ay içinde internet gerekmez.
 * NOT: Ağ işlemi yaptığı için ana thread'den çağırmayın.
 */
object PrayerTimes {
    private val ADLAR = listOf(
        "Fajr" to "İmsak",
        "Sunrise" to "Güneş",
        "Dhuhr" to "Öğle",
        "Asr" to "İkindi",
        "Maghrib" to "Akşam",
        "Isha" to "Yatsı",
    )
    const val GUNES = "Güneş"

    fun gun(c: Context, tarih: LocalDate): List<Vakit>? {
        val lat = Prefs.lat(c) ?: return null
        val lng = Prefs.lng(c) ?: return null
        val anahtar = String.format(
            Locale.US, "ay_%04d_%02d_%.2f_%.2f", tarih.year, tarih.monthValue, lat, lng
        )
        val json = Prefs.onbellek(c, anahtar)
            ?: indir(tarih.year, tarih.monthValue, lat, lng)?.also { Prefs.onbellekYaz(c, anahtar, it) }
            ?: return null

        return try {
            val gunler = JSONObject(json).getJSONArray("data")
            val t = gunler.getJSONObject(tarih.dayOfMonth - 1).getJSONObject("timings")
            val zone = ZoneId.systemDefault()
            ADLAR.map { (k, ad) ->
                val saat = t.getString(k).substring(0, 5) // "05:12 (+03)" -> "05:12"
                val ms = tarih.atTime(LocalTime.parse(saat)).atZone(zone).toInstant().toEpochMilli()
                Vakit(ad, ms, saat)
            }
        } catch (e: Exception) {
            null
        }
    }

    /** Şu andan sonraki ilk ezan vakti (Güneş hariç). */
    fun sonraki(c: Context): Vakit? {
        val simdi = System.currentTimeMillis()
        val bugun = LocalDate.now()
        for (i in 0L..2L) {
            gun(c, bugun.plusDays(i))
                ?.firstOrNull { it.zaman > simdi && it.ad != GUNES }
                ?.let { return it }
        }
        return null
    }

    private fun indir(yil: Int, ay: Int, lat: Double, lng: Double): String? = try {
        val url = String.format(
            Locale.US,
            "https://api.aladhan.com/v1/calendar/%d/%d?latitude=%.6f&longitude=%.6f&method=13",
            yil, ay, lat, lng
        )
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 8000
        con.readTimeout = 8000
        if (con.responseCode == 200) con.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) {
        null
    }
}
