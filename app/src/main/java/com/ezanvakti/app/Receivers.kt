package com.ezanvakti.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Vakit (veya hatırlatma) geldiğinde çalışır, sonra bir sonraki olayı kurar. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val ad = intent.getStringExtra("ad") ?: "Ezan"
        when {
            intent.getStringExtra("tur") == Scheduler.TUR_HATIRLATMA ->
                Bildirim.hatirlatma(c, ad, intent.getIntExtra("dk", 0))
            Prefs.sesAcik(c) -> AdhanService.baslat(c, ad)
            else -> {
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
