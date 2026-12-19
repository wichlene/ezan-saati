package com.ezanvakti.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Diyanet İşleri Başkanlığı'nın il/ilçe bazında yayınladığı resmi vakitler.
 * Kaynak: ezanvakti.emushaf.net (Diyanet verisinin aynısı, ~30 günlük).
 * 19.12.2026 İstanbul için namazvakitleri.diyanet.gov.tr ile birebir aynı olduğu kontrol edildi.
 * Ağ kullanır; ana thread'den çağırmayın.
 */
object Diyanet {
    private const val TABAN = "https://ezanvakti.emushaf.net"
    private const val TURKIYE = "2"
    private val GUN_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    data class Yer(val id: String, val ad: String)

    // ---------------- Listeler ----------------

    fun sehirler(c: Context): List<Yer> = liste(c, "dy_sehirler", "$TABAN/sehirler/$TURKIYE", "SehirID", "SehirAdi")

    fun ilceler(c: Context, sehirId: String): List<Yer> =
        liste(c, "dy_ilceler_$sehirId", "$TABAN/ilceler/$sehirId", "IlceID", "IlceAdi")

    private fun liste(c: Context, anahtar: String, url: String, idAlani: String, adAlani: String): List<Yer> {
        val json = Prefs.onbellek(c, anahtar) ?: getir(url)?.also { Prefs.onbellekKalici(c, anahtar, it) } ?: return emptyList()
        return try {
            val a = JSONArray(json)
            (0 until a.length()).map { a.getJSONObject(it).let { o -> Yer(o.getString(idAlani), o.getString(adAlani)) } }
        } catch (e: Exception) {
            emptyList()
        }
    }

    // ---------------- Konumdan ilçe bulma ----------------

    /** "İstanbul" -> "ISTANBUL", "Kadıköy" -> "KADIKOY" */
    fun sade(s: String): String = s.uppercase(Locale("tr", "TR"))
        .replace('İ', 'I').replace('Ş', 'S').replace('Ğ', 'G')
        .replace('Ü', 'U').replace('Ö', 'O').replace('Ç', 'C')
        .replace('Â', 'A').replace('Î', 'I').replace('Û', 'U')
        .filter { it in 'A'..'Z' }

    /**
     * İl ve ilçe adından Diyanet ilçe kodunu bulur.
     * İlçe Diyanet listesinde yoksa (Diyanet bazı ilçeleri il merkezine bağlar) il merkezini seçer.
     */
    fun eslestir(c: Context, il: String?, ilceAdaylari: List<String>): Pair<Yer, Yer>? {
        if (il.isNullOrBlank()) return null
        val sehir = sehirler(c).firstOrNull { sade(it.ad) == sade(il) } ?: return null
        val ilceler = ilceler(c, sehir.id)
        if (ilceler.isEmpty()) return null
        val ilce = ilceAdaylari.firstNotNullOfOrNull { aday -> ilceler.firstOrNull { sade(it.ad) == sade(aday) } }
            ?: ilceler.firstOrNull { sade(it.ad) == sade(sehir.ad) }
            ?: ilceler.first()
        return sehir to ilce
    }

    // ---------------- Vakitler ----------------

    private fun vakitListesi(c: Context, ilceId: String, tarih: LocalDate): JSONObject? {
        val anahtar = "dv_$ilceId"
        val aranan = tarih.format(GUN_FORMAT)
        fun bul(json: String?): JSONObject? = json?.let {
            runCatching {
                val a = JSONArray(it)
                (0 until a.length()).map { i -> a.getJSONObject(i) }.firstOrNull { o -> o.getString("MiladiTarihKisa") == aranan }
            }.getOrNull()
        }
        bul(Prefs.onbellek(c, anahtar))?.let { return it }
        // İnternet yokken her ekran açılışında beklememek için başarısız denemeden sonra 30 dk bekle.
        val denemeAnahtari = "dv_deneme_$ilceId"
        if (System.currentTimeMillis() - Prefs.zaman(c, denemeAnahtari) < 30 * 60_000L) return null
        val yeni = getir("$TABAN/vakitler/$ilceId") ?: run { Prefs.zamanYaz(c, denemeAnahtari); return null }
        Prefs.onbellekKalici(c, anahtar, yeni)
        return bul(yeni)
    }

    fun gun(c: Context, ilceId: String, tarih: LocalDate): List<Vakit>? {
        val g = vakitListesi(c, ilceId, tarih) ?: return null
        // Önbellek bitmeden yenile ki internet yokken de günlerce çalışsın.
        if (tarih == LocalDate.now()) vakitListesi(c, ilceId, tarih.plusDays(7))
        return try {
            val zone = ZoneId.of("Europe/Istanbul")
            listOf(
                "Imsak" to "İmsak", "Gunes" to "Güneş", "Ogle" to "Öğle",
                "Ikindi" to "İkindi", "Aksam" to "Akşam", "Yatsi" to "Yatsı",
            ).map { (k, ad) ->
                val saat = g.getString(k).take(5)
                Vakit(ad, tarih.atTime(LocalTime.parse(saat)).atZone(zone).toInstant().toEpochMilli(), saat)
            }
        } catch (e: Exception) {
            null
        }
    }

    fun hicri(c: Context, ilceId: String, tarih: LocalDate): String? =
        runCatching { vakitListesi(c, ilceId, tarih)?.getString("HicriTarihUzun") }.getOrNull()

    private fun getir(url: String): String? = try {
        val con = URL(url).openConnection() as HttpURLConnection
        con.connectTimeout = 10_000
        con.readTimeout = 10_000
        if (con.responseCode == 200) con.inputStream.bufferedReader().use { it.readText() } else null
    } catch (e: Exception) {
        null
    }
}
