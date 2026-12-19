package com.ezanvakti.app

import android.content.Context

object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("ezan", Context.MODE_PRIVATE)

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

    fun onbellek(c: Context, anahtar: String): String? = p(c).getString(anahtar, null)

    fun onbellekYaz(c: Context, anahtar: String, deger: String) {
        // Eski ayların verilerini temizle, sadece yenisini tut.
        val e = p(c).edit()
        p(c).all.keys.filter { it.startsWith("ay_") && it != anahtar }
            .sortedDescending().drop(3).forEach { e.remove(it) }
        e.putString(anahtar, deger).apply()
    }

    fun sonrakiYaz(c: Context, metin: String) = p(c).edit().putString("sonraki", metin).apply()
    fun sonraki(c: Context): String = p(c).getString("sonraki", "") ?: ""
}
