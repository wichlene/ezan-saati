package com.ezanvakti.app

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build

/** Sadece bir sonraki vakit için alarm kurar; alarm çalınca bir sonrakini kurar. */
object Scheduler {

    /** Ağ kullanabilir; ana thread'den çağırmayın. */
    fun planla(c: Context) {
        val v = PrayerTimes.sonraki(c) ?: return
        val am = c.getSystemService(AlarmManager::class.java)
        val intent = Intent(c, AlarmReceiver::class.java).putExtra("ad", v.ad)
        val pi = PendingIntent.getBroadcast(
            c, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        if (tamZamanliIzinVar(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, v.zaman, pi)
        } else {
            // İzin yoksa birkaç dakika gecikebilir.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, v.zaman, pi)
        }
        Prefs.sonrakiYaz(c, "${v.ad} ${v.saat}")
    }

    fun tamZamanliIzinVar(c: Context): Boolean =
        Build.VERSION.SDK_INT < 31 ||
            c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
}
