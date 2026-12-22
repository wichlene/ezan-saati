package com.ezanvakti.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Vakit (veya hatırlatma) geldiğinde çalışır, sonra bir sonraki olayı kurar. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val ad = intent.getStringExtra("ad") ?: "Ezan"
        val tur = intent.getStringExtra("tur")
        val hedef = intent.getLongExtra("zaman", 0L)
        val fark = if (hedef > 0) System.currentTimeMillis() - hedef else 0L   // + geç, - erken
        val farkMetni = if (hedef > 0) " (${if (fark >= 0) "+" else ""}${fark / 1000} sn)" else ""
        when {
            // Telefon alarmı erken tetiklediyse çalma; yeniden kur.
            fark < -90_000L -> Prefs.gunlukYaz(c, "ERKEN tetiklendi, atlandı: $ad$farkMetni")
            tur == Scheduler.TUR_HATIRLATMA -> {
                Prefs.gunlukYaz(c, "Hatırlatma: $ad$farkMetni")
                Bildirim.hatirlatma(c, ad, intent.getIntExtra("dk", 0))
            }
            // 10 dakikadan fazla geciktiyse ezan sesi yerine sadece bildirim.
            fark > 10 * 60_000L -> {
                Prefs.gunlukYaz(c, "GECİKTİ, sadece bildirim: $ad$farkMetni")
                Bildirim.vakit(c, ad)
                Bildirim.ayet(c)
            }
            Prefs.sesAcik(c) -> {
                Prefs.gunlukYaz(c, "Ezan okundu: $ad$farkMetni")
                AdhanService.baslat(c, ad)
            }
            else -> {
                Prefs.gunlukYaz(c, "Bildirim (ses kapalı): $ad$farkMetni")
                Bildirim.vakit(c, ad)
                Bildirim.ayet(c)
            }
        }
        val sonuc = goAsync()
        Thread {
            try { Scheduler.planla(c) } finally { sonuc.finish() }
        }.start()
    }
}

/** Telefon açılınca, saat değişince veya uygulama güncellenince alarmı yeniden kurar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val sonuc = goAsync()
        Thread {
            try { Scheduler.planla(c) } finally { sonuc.finish() }
        }.start()
    }
}
