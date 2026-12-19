package com.ezanvakti.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Vakit geldiğinde çalışır: ezanı başlatır ve bir sonraki vakti kurar. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        AdhanService.baslat(c, intent.getStringExtra("ad") ?: "Ezan")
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
