package com.ezanvakti.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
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

/** Ezan sesini çalan servis. Bildirimde "Durdur" düğmesi vardır. */
class AdhanService : Service() {

    private var player: MediaPlayer? = null

    companion object {
        private const val KANAL = "ezan"
        private const val YEDEK_KANAL = "ezan_yedek"
        private const val DURDUR = "durdur"

        fun baslat(c: Context, ad: String) {
            val i = Intent(c, AdhanService::class.java).putExtra("ad", ad)
            try {
                c.startForegroundService(i)
            } catch (e: Exception) {
                // Sistem servisi başlatmaya izin vermezse en azından sesli bildirim göster.
                yedekBildirim(c, ad)
            }
        }

        fun durdur(c: Context) {
            c.stopService(Intent(c, AdhanService::class.java))
        }

        private fun kanallar(c: Context) {
            val nm = c.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(
                NotificationChannel(KANAL, "Ezan", NotificationManager.IMPORTANCE_HIGH)
                    .apply { setSound(null, null) } // sesi MediaPlayer çalıyor
            )
            nm.createNotificationChannel(
                NotificationChannel(YEDEK_KANAL, "Ezan (yedek)", NotificationManager.IMPORTANCE_HIGH)
            )
        }

        private fun yedekBildirim(c: Context, ad: String) {
            kanallar(c)
            val n = Notification.Builder(c, YEDEK_KANAL)
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentTitle("$ad vakti")
                .setContentText("Ezan vakti girdi")
                .setAutoCancel(true)
                .build()
            try { c.getSystemService(NotificationManager::class.java).notify(2, n) } catch (_: Exception) {}
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == DURDUR) {
            stopSelf()
            return START_NOT_STICKY
        }
        val ad = intent?.getStringExtra("ad") ?: "Ezan"
        kanallar(this)

        val ac = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val dur = PendingIntent.getService(
            this, 1, Intent(this, AdhanService::class.java).setAction(DURDUR),
            PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(this, KANAL)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$ad vakti")
            .setContentText("Ezan okunuyor")
            .setContentIntent(ac)
            .setDeleteIntent(dur)
            .addAction(Notification.Action.Builder(null, "Durdur", dur).build())
            .build()

        ServiceCompat.startForeground(
            this, 1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )
        cal()
        return START_NOT_STICKY
    }

    private fun cal() {
        player?.release()
        // res/raw/ezan.mp3 varsa onu çalar; yoksa telefonun alarm sesini çalar.
        val id = resources.getIdentifier("ezan", "raw", packageName)
        val uri: Uri = if (id != 0) Uri.parse("android.resource://$packageName/$id")
        else RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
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
        } catch (e: Exception) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
