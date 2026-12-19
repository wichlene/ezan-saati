package com.ezanvakti.app

import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.IBinder
import androidx.core.app.ServiceCompat

/** Ezan sesini çalan servis. Bildirimde "Durdur" düğmesi var. Ezan bitince ayet bildirimi gelir. */
class AdhanService : Service() {

    private var player: MediaPlayer? = null
    private var ayetGonderildi = false

    companion object {
        private const val DURDUR = "durdur"

        /** Ezan çalarken güncelleme kurulmasın diye. */
        @Volatile var caliyor = false

        fun baslat(c: Context, ad: String) {
            val i = Intent(c, AdhanService::class.java).putExtra("ad", ad)
            try {
                c.startForegroundService(i)
            } catch (e: Exception) {
                // Sistem servisi başlatmaya izin vermezse en azından sesli bildirim göster.
                Bildirim.vakit(c, ad)
                Bildirim.ayet(c)
            }
        }

        fun durdur(c: Context) {
            c.stopService(Intent(c, AdhanService::class.java))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == DURDUR) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ad = intent?.getStringExtra("ad") ?: "Ezan"
        caliyor = true
        Bildirim.kanallar(this)

        val dur = PendingIntent.getService(
            this, 1, Intent(this, AdhanService::class.java).setAction(DURDUR),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Bildirim.temel(this, Bildirim.EZAN)
            .setContentTitle("$ad vakti")
            .setContentText("Ezan okunuyor")
            .setDeleteIntent(dur)
            .addAction(Notification.Action.Builder(null, "Durdur", dur).build())
            .build()

        ServiceCompat.startForeground(
            this, Bildirim.ID_EZAN, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        cal()
        return START_NOT_STICKY
    }

    private fun sesKaynagi(): List<Uri> {
        val liste = mutableListOf<Uri>()
        Prefs.sesUri(this)?.let { liste += Uri.parse(it) }                 // kullanıcının seçtiği
        val id = resources.getIdentifier("ezan", "raw", packageName)       // uygulamaya eklenmiş
        if (id != 0) liste += Uri.parse("android.resource://$packageName/$id")
        RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.let { liste += it } // yedek
        return liste
    }

    private fun cal() {
        player?.release()
        player = null
        for (uri in sesKaynagi()) {
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ALARM)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    setDataSource(this@AdhanService, uri)
                    setOnCompletionListener { stopSelf() }
                    setOnErrorListener { _, _, _ -> stopSelf(); true }
                    prepare()
                    start()
                }
                return
            } catch (e: Exception) {
                player?.release()
                player = null
            }
        }
        stopSelf()
    }

    override fun onDestroy() {
        caliyor = false
        player?.release()
        player = null
        if (!ayetGonderildi) {
            ayetGonderildi = true
            Bildirim.ayet(this)
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
