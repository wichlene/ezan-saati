package com.ezanvakti.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

object Bildirim {
    const val EZAN = "ezan_v2"        // ezan çalarken (ses MediaPlayer'dan)
    const val VAKIT = "vakit"         // sessiz modda vakit bildirimi
    const val HATIRLATMA = "hatirlatma"
    const val AYET = "ayet"

    const val ID_EZAN = 1
    private const val ID_VAKIT = 10
    private const val ID_HATIRLATMA = 11
    private const val ID_AYET = 12

    fun kanallar(c: Context) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(EZAN, "Ezan", NotificationManager.IMPORTANCE_HIGH)
                    .apply { setSound(null, null); description = "Ezan okunurken gösterilir" },
                NotificationChannel(VAKIT, "Vakit bildirimi", NotificationManager.IMPORTANCE_HIGH)
                    .apply { description = "Ezan sesi kapalıyken vakit girince" },
                NotificationChannel(HATIRLATMA, "Vakit hatırlatması", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { description = "Vakitten birkaç dakika önce" },
                NotificationChannel(AYET, "Günün ayeti", NotificationManager.IMPORTANCE_DEFAULT)
                    .apply { setSound(null, null); description = "Ezandan sonra bir ayet" },
            )
        )
    }

    fun uygulamayiAc(c: Context): PendingIntent = PendingIntent.getActivity(
        c, 0, Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun temel(c: Context, kanal: String): Notification.Builder =
        Notification.Builder(c, kanal)
            .setSmallIcon(R.drawable.ic_bildirim)
            .setColor(0xFF00695C.toInt())
            .setContentIntent(uygulamayiAc(c))

    private fun goster(c: Context, id: Int, n: Notification) {
        kanallar(c)
        try { c.getSystemService(NotificationManager::class.java).notify(id, n) } catch (_: Exception) {}
    }

    fun vakit(c: Context, ad: String) = goster(
        c, ID_VAKIT,
        temel(c, VAKIT).setContentTitle("$ad vakti girdi").setAutoCancel(true).build()
    )

    fun hatirlatma(c: Context, ad: String, dk: Int) = goster(
        c, ID_HATIRLATMA,
        temel(c, HATIRLATMA).setContentTitle("$ad vaktine $dk dakika kaldı").setAutoCancel(true).build()
    )

    /** Hazırdaki ayeti bildirim olarak gösterir, sonra bir sonrakini indirir. */
    fun ayet(c: Context) {
        if (!Prefs.ayetBildirim(c)) return
        val a = Ayet.oku(Prefs.ayetHazir(c)) ?: return
        Prefs.ayetSonYaz(c, a.json())
        Prefs.ayetHazirYaz(c, null)
        goster(
            c, ID_AYET,
            temel(c, AYET)
                .setContentTitle("Günün ayeti")
                .setContentText(a.meal)
                .setStyle(Notification.BigTextStyle().bigText("${a.meal}\n\n${a.kaynak}"))
                .setAutoCancel(true)
                .build()
        )
        Thread { Ayetler.hazirla(c.applicationContext) }.start()
    }
}
