package com.ezanvakti.app

import android.content.Context

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("ezan", Context.MODE_PRIVATE)

    // ---------- Konum ----------
    fun konumKaydet(c: Context, lat: Double, lng: Double, yer: String) {
        p(c).edit()
            .putString("lat", lat.toString())
            .putString("lng", lng.toString())
            .putString("yer", yer)
            .apply()
    }

    fun lat(c: Context): Double? = p(c).getString("lat", null)?.toDoubleOrNull()
    fun lng(c: Context): Double? = p(c).getString("lng", null)?.toDoubleOrNull()
    fun yer(c: Context): String = p(c).getString("yer", "") ?: ""

    // ---------- Ayarlar ----------
    fun ezanAcik(c: Context, vakit: String) = p(c).getBoolean("ezan_$vakit", true)
    fun ezanAcikYaz(c: Context, vakit: String, v: Boolean) = p(c).edit().putBoolean("ezan_$vakit", v).apply()

    /** Vakitten kaç dakika önce hatırlatılsın (0 = kapalı). */
    fun hatirlatmaDk(c: Context) = p(c).getInt("hatirlatma", 0)
    fun hatirlatmaDkYaz(c: Context, dk: Int) = p(c).edit().putInt("hatirlatma", dk).apply()

    /** false ise ezan sesi çalmaz, sadece bildirim gelir. */
    fun sesAcik(c: Context) = p(c).getBoolean("ses", true)
    fun sesAcikYaz(c: Context, v: Boolean) = p(c).edit().putBoolean("ses", v).apply()

    /** Kullanıcının seçtiği ezan ses dosyası. */
    fun sesUri(c: Context): String? = p(c).getString("ses_uri", null)
    fun sesAdi(c: Context): String? = p(c).getString("ses_adi", null)
    fun sesYaz(c: Context, uri: String?, ad: String?) =
        p(c).edit().putString("ses_uri", uri).putString("ses_adi", ad).apply()

    fun ayetBildirim(c: Context) = p(c).getBoolean("ayet_bildirim", true)
    fun ayetBildirimYaz(c: Context, v: Boolean) = p(c).edit().putBoolean("ayet_bildirim", v).apply()

    // ---------- Ayet ----------
    /** Bir sonraki ezandan sonra gösterilecek, önceden indirilmiş ayet. */
    fun ayetHazir(c: Context): String? = p(c).getString("ayet_hazir", null)
    fun ayetHazirYaz(c: Context, json: String?) = p(c).edit().putString("ayet_hazir", json).apply()

    /** Ekranda gösterilen son ayet. */
    fun ayetSon(c: Context): String? = p(c).getString("ayet_son", null)
    fun ayetSonYaz(c: Context, json: String?) = p(c).edit().putString("ayet_son", json).apply()

    // ---------- Önbellek ----------
    fun onbellek(c: Context, anahtar: String): String? = p(c).getString(anahtar, null)

    fun onbellekYaz(c: Context, anahtar: String, deger: String) {
        val e = p(c).edit()
        p(c).all.keys.filter { it.startsWith("ay_") && it != anahtar }
            .sortedDescending().drop(3).forEach { e.remove(it) }
        e.putString(anahtar, deger).apply()
    }

    fun sonrakiYaz(c: Context, metin: String) = p(c).edit().putString("sonraki", metin).apply()
    fun sonraki(c: Context): String = p(c).getString("sonraki", "") ?: ""
}
