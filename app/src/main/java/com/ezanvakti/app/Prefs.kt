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

    fun ulke(c: Context): String? = p(c).getString("ulke", null)
    fun ulkeYaz(c: Context, kod: String?) = p(c).edit().putString("ulke", kod).apply()

    // ---------- Diyanet il/ilçe ----------
    fun ilceId(c: Context): String? = p(c).getString("ilce_id", null)
    fun ilceAdi(c: Context): String = p(c).getString("ilce_adi", "") ?: ""
    fun sehirAdi(c: Context): String = p(c).getString("sehir_adi", "") ?: ""
    /** true: kullanıcı ilçeyi elle seçti, konum değişse de değiştirme. */
    fun ilceManuel(c: Context) = p(c).getBoolean("ilce_manuel", false)
    fun ilceYaz(c: Context, sehir: String?, ilceId: String?, ilce: String?, manuel: Boolean) = p(c).edit()
        .putString("sehir_adi", sehir).putString("ilce_id", ilceId).putString("ilce_adi", ilce)
        .putBoolean("ilce_manuel", manuel).apply()

    fun zaman(c: Context, anahtar: String) = p(c).getLong(anahtar, 0L)
    fun zamanYaz(c: Context, anahtar: String) = p(c).edit().putLong(anahtar, System.currentTimeMillis()).apply()

    // ---------- Ayarlar ----------
    fun ezanAcik(c: Context, vakit: String) = p(c).getBoolean("ezan_$vakit", true)
    fun ezanAcikYaz(c: Context, vakit: String, v: Boolean) = p(c).edit().putBoolean("ezan_$vakit", v).apply()

    /** Ezan vakitten kaç dakika önce başlasın (varsayılan 1). */
    fun ezanErkenDk(c: Context) = p(c).getInt("erken", 1)
    fun ezanErkenDkYaz(c: Context, dk: Int) = p(c).edit().putInt("erken", dk).apply()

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

    fun onbellekKalici(c: Context, anahtar: String, deger: String) = p(c).edit().putString(anahtar, deger).apply()

    /** Son 30 olay (planlama / çalma) — sorun olursa sebebini görmek için. */
    fun gunluk(c: Context): List<String> =
        (p(c).getString("gunluk", "") ?: "").split("\n").filter { it.isNotBlank() }

    fun gunlukYaz(c: Context, satir: String) {
        val zaman = java.time.LocalDateTime.now().format(java.time.format.DateTimeFormatter.ofPattern("dd.MM HH:mm:ss"))
        val liste = (listOf("$zaman  $satir") + gunluk(c)).take(30)
        p(c).edit().putString("gunluk", liste.joinToString("\n")).apply()
    }

    fun sonrakiYaz(c: Context, metin: String) = p(c).edit().putString("sonraki", metin).apply()
    fun sonraki(c: Context): String = p(c).getString("sonraki", "") ?: ""
}
