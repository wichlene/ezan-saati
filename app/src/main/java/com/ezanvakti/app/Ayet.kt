package com.ezanvakti.app

import android.content.Context
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class Ayet(val arapca: String, val meal: String, val kaynak: String) {
    fun json(): String = JSONObject().put("a", arapca).put("m", meal).put("k", kaynak).toString()

    companion object {
        fun oku(s: String?): Ayet? = s?.let {
            runCatching {
                val j = JSONObject(it)
                Ayet(j.getString("a"), j.getString("m"), j.getString("k"))
            }.getOrNull()
        }
    }
}

/**
 * Ayetler alquran.cloud'dan indirilir: Arapça metin + Diyanet İşleri meali (tr.diyanet).
 * Liste namaz, zikir, dua, sabır ve rahmet konulu, tek başına anlamı tam olan ayetlerden seçildi.
 */
object Ayetler {
    private val LISTE = listOf(
        "2:3", "2:45", "2:152", "2:153", "2:186", "2:201", "2:238", "2:286",
        "3:8", "3:139", "3:159", "3:200", "4:103", "6:162", "7:205", "11:114",
        "13:28", "14:7", "14:40", "17:78", "20:14", "20:114", "20:132", "22:77",
        "23:1", "23:2", "25:63", "29:45", "30:17", "31:17", "33:41", "39:53",
        "40:60", "49:10", "49:13", "50:16", "55:13", "57:4", "62:9", "65:3",
        "70:23", "87:14", "87:15", "94:5", "98:5", "108:2", "112:1",
    )

    private val SURELER = mapOf(
        2 to "Bakara", 3 to "Âl-i İmrân", 4 to "Nisâ", 6 to "En'âm", 7 to "A'râf",
        11 to "Hûd", 13 to "Ra'd", 14 to "İbrâhîm", 17 to "İsrâ", 20 to "Tâhâ",
        22 to "Hac", 23 to "Mü'minûn", 25 to "Furkân", 29 to "Ankebût", 30 to "Rûm",
        31 to "Lokmân", 33 to "Ahzâb", 39 to "Zümer", 40 to "Mü'min", 49 to "Hucurât",
        50 to "Kâf", 55 to "Rahmân", 57 to "Hadîd", 62 to "Cuma", 65 to "Talâk",
        70 to "Meâric", 87 to "A'lâ", 94 to "İnşirâh", 98 to "Beyyine", 108 to "Kevser",
        112 to "İhlâs",
    )

    /** Ağ kullanır; ana thread'den çağırmayın. */
    fun getir(haric: String? = null): Ayet? = try {
        val ref = LISTE.filter { it != haric }.random()
        val con = URL("https://api.alquran.cloud/v1/ayah/$ref/editions/quran-uthmani,tr.diyanet")
            .openConnection() as HttpURLConnection
        con.connectTimeout = 8000
        con.readTimeout = 8000
        val data = JSONObject(con.inputStream.bufferedReader().use { it.readText() }).getJSONArray("data")
        val ar = data.getJSONObject(0)
        val tr = data.getJSONObject(1)
        val sure = ar.getJSONObject("surah")
        val no = sure.getInt("number")
        val ad = SURELER[no] ?: sure.optString("englishName")
        Ayet(
            arapca = ar.getString("text").trim(),
            meal = tr.getString("text").trim(),
            kaynak = "$ad Suresi, ${ar.getInt("numberInSurah")}. ayet",
        )
    } catch (e: Exception) {
        null
    }

    /** Sonraki ezan için bir ayeti önceden indirir (internet yokken de bildirim gelsin diye). */
    fun hazirla(c: Context) {
        if (Prefs.ayetHazir(c) != null) return
        getir()?.let { Prefs.ayetHazirYaz(c, it.json()) }
    }
}
