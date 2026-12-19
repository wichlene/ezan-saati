package com.ezanvakti.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import java.time.LocalDate

/** Sadece bir sonraki olay (ezan veya hatırlatma) için alarm kurar; alarm çalınca sonrakini kurar. */
object Scheduler {
    const val TUR_EZAN = "ezan"
    const val TUR_HATIRLATMA = "hatirlatma"

    data class Olay(val zaman: Long, val ad: String, val tur: String, val saat: String)

    fun sonrakiOlay(c: Context): Olay? {
        val simdi = System.currentTimeMillis()
        val dk = Prefs.hatirlatmaDk(c)
        val erken = Prefs.ezanErkenDk(c)
        val bugun = LocalDate.now()
        for (i in 0L..2L) {
            val gun = PrayerTimes.gun(c, bugun.plusDays(i)) ?: continue
            val olay = gun
                .filter { it.ad != PrayerTimes.GUNES && Prefs.ezanAcik(c, it.ad) }
                .flatMap { v ->
                    listOfNotNull(
                        if (dk > erken) Olay(v.zaman - dk * 60_000L, v.ad, TUR_HATIRLATMA, v.saat) else null,
                        Olay(v.zaman - erken * 60_000L, v.ad, TUR_EZAN, v.saat),
                    )
                }
                .filter { it.zaman > simdi }
                .minByOrNull { it.zaman }
            if (olay != null) return olay
        }
        return null
    }

    /** Ağ kullanabilir; ana thread'den çağırmayın. */
    fun planla(c: Context) {
        try { planlaIc(c) } catch (e: Throwable) { android.util.Log.e("EzanSaati", "Planlama hatası", e) }
    }

    private fun planlaIc(c: Context) {
        val am = c.getSystemService(AlarmManager::class.java)
        val intent = Intent(c, AlarmReceiver::class.java)
        val olay = sonrakiOlay(c)
        if (olay == null) {
            PendingIntent.getBroadcast(c, 1, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am.cancel(it) }
            Prefs.sonrakiYaz(c, "")
            return
        }
        intent.putExtra("ad", olay.ad).putExtra("tur", olay.tur).putExtra("dk", Prefs.hatirlatmaDk(c))
        val pi = PendingIntent.getBroadcast(
            c, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (tamZamanliIzinVar(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, olay.zaman, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, olay.zaman, pi)
        }
        Prefs.sonrakiYaz(c, "${olay.ad} ${olay.saat}")
        Ayetler.hazirla(c)
    }

    fun tamZamanliIzinVar(c: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
