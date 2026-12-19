package com.ezanvakti.app

import android.content.Context
import org.json.JSONArray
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
    val EZAN_VAKITLERI = ADLAR.map { it.second }.filter { it != GUNES }

    private val HICRI_AYLAR = listOf(
        "Muharrem", "Safer", "Rebiülevvel", "Rebiülahir", "Cemaziyelevvel", "Cemaziyelahir",
        "Recep", "Şaban", "Ramazan", "Şevval", "Zilkade", "Zilhicce",
    )

    private fun gunJson(c: Context, tarih: LocalDate): JSONObject? {
        val lat = Prefs.lat(c) ?: return null
        val lng = Prefs.lng(c) ?: return null
        val anahtar = String.format(
            Locale.US, "ay_%04d_%02d_%.2f_%.2f", tarih.year, tarih.monthValue, lat, lng
        )
        val json = Prefs.onbellek(c, anahtar)
            ?: indir(tarih.year, tarih.monthValue, lat, lng)?.also { Prefs.onbellekYaz(c, anahtar, it) }
            ?: return null
        return try {
            val gunler: JSONArray = JSONObject(json).getJSONArray("data")
            gunler.getJSONObject(tarih.dayOfMonth - 1)
        } catch (e: Exception) {
            null
        }
    }

    /** Türkiye'de Diyanet'in ilçe vakitleri; değilse (veya alınamazsa) hesaplanan vakitler. */
    fun gun(c: Context, tarih: LocalDate): List<Vakit>? =
        Prefs.ilceId(c)?.let { Diyanet.gun(c, it, tarih) } ?: hesaplanan(c, tarih)

    /** Vakitler Diyanet'in resmi ilçe verisinden mi geliyor? */
    fun diyanetten(c: Context): Boolean = Prefs.ilceId(c) != null

    private fun hesaplanan(c: Context, tarih: LocalDate): List<Vakit>? {
        val g = gunJson(c, tarih) ?: return null
        return try {
            val t = g.getJSONObject("timings")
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

    /** Ör. "28 Cemaziyelahir 1448" */
    fun hicri(c: Context, tarih: LocalDate): String? =
        Prefs.ilceId(c)?.let { Diyanet.hicri(c, it, tarih) } ?: hicriHesaplanan(c, tarih)

    private fun hicriHesaplanan(c: Context, tarih: LocalDate): String? = try {
        val h = gunJson(c, tarih)?.getJSONObject("date")?.getJSONObject("hijri") ?: null
        h?.let {
            val ay = it.getJSONObject("month").getInt("number")
            "${it.getString("day").toInt()} ${HICRI_AYLAR[ay - 1]} ${it.getString("year")}"
        }
    } catch (e: Exception) {
        null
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
