package com.ezanvakti.app

import android.app.Activity
import android.app.AlertDialog
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.IntentCompat
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

/**
 * Otomatik güncelleme (sadece GitHub sürümünde).
 * - GitHub Releases'taki en yeni "vN" sürümünü kontrol eder.
 * - Android 12+ ve uygulama kendini daha önce bir kere güncellediyse: arka planda SESSİZCE kurar.
 * - İlk seferde (veya eski Android'de) Android bir kere onay ister.
 * - Ezan okunurken veya uygulama ekrandayken sessiz kurulum yapmaz (uygulama kapanmasın diye).
 */
object Updater {
    private const val KANAL = "guncelleme"
    private const val BILDIRIM_ID = 30
    private const val PREF = "guncelleme"

    @Volatile private var calisiyor = false

    data class Surum(val numara: Int, val apkUrl: String, val notlar: String)

    // ---------------- Ekrandan çağrılanlar ----------------

    /** Uygulama açılınca (sessiz=true) veya "Güncellemeleri kontrol et" düğmesiyle (sessiz=false). */
    fun kontrol(a: Activity, sessiz: Boolean) {
        // Güncelleme sistemi ne olursa olsun uygulamayı çökertmemeli.
        runCatching { GuncellemeIsi.planla(a) }
        val c = a.applicationContext
        thread {
            val s = enYeni()
            a.runOnUiThread {
                if (a.isFinishing) return@runOnUiThread
                when {
                    s == null -> if (!sessiz) mesaj(a, "Güncelleme kontrol edilemedi.")
                    s.numara <= BuildConfig.VERSION_CODE -> if (!sessiz) mesaj(a, "Uygulama güncel (sürüm ${BuildConfig.VERSION_CODE}).")
                    !sessiz -> {
                        // Kullanıcı istedi: hemen kur.
                        if (izinIste(a)) {
                            mesaj(a, "Güncelleniyor… Uygulama kapanırsa birkaç saniye sonra tekrar aç.")
                            thread { indirVeKur(c, s, onYuz = true) }
                        }
                    }
                    sessizKurulabilir(c) -> {
                        // Arka planda indir; uygulama arka plana geçince sessizce kurulur.
                        thread { indir(c, s) }
                    }
                    else -> ilkOnayPenceresi(a, s)
                }
            }
        }
    }

    /** Uygulama arka plana geçince: indirilmiş güncelleme varsa sessizce kur. */
    fun arkaPlanda(c: Context) {
        val ctx = c.applicationContext
        thread {
            if (!sessizKurulabilir(ctx)) return@thread
            val s = enYeni() ?: return@thread
            if (s.numara > BuildConfig.VERSION_CODE) indirVeKur(ctx, s, onYuz = false)
        }
    }

    private fun ilkOnayPenceresi(a: Activity, s: Surum) {
        AlertDialog.Builder(a)
            .setTitle("Güncelleme var")
            .setMessage(
                "Yeni sürüm: ${s.numara} (yüklü: ${BuildConfig.VERSION_CODE})\n\n" +
                    (if (s.notlar.isNotBlank()) s.notlar.take(400) + "\n\n" else "") +
                    "Android bu ilk güncellemede bir kere onay ister. Sonraki güncellemeler otomatik kurulur."
            )
            .setPositiveButton("Güncelle") { _, _ ->
                if (izinIste(a)) {
                    mesaj(a, "İndiriliyor…")
                    thread { indirVeKur(a.applicationContext, s, onYuz = true) }
                }
            }
            .setNegativeButton("Sonra", null)
            .show()
    }

    /** "Bilinmeyen uygulamaları yükle" izni yoksa ayarlara götürür. */
    private fun izinIste(a: Activity): Boolean {
        if (a.packageManager.canRequestPackageInstalls()) return true
        AlertDialog.Builder(a)
            .setTitle("Güncelleme izni")
            .setMessage("Uygulamanın kendini güncelleyebilmesi için açılan ekranda \"Bu kaynaktan izin ver\"i aç, sonra geri dön.")
            .setPositiveButton("Ayarları aç") { _, _ ->
                runCatching {
                    a.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}")))
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
        return false
    }

    // ---------------- Arka plan ----------------

    /** Periyodik iş (6 saatte bir) buradan çağırır. */
    fun arkaPlanKontrol(c: Context) {
        val s = enYeni() ?: return
        if (s.numara <= BuildConfig.VERSION_CODE) return
        if (sessizKurulabilir(c)) {
            indirVeKur(c, s, onYuz = false)
        } else {
            bildir(c, "Ezan Saati güncellemesi var", "Kurmak için dokun (sürüm ${s.numara})", Bildirim.uygulamayiAc(c))
        }
    }

    /** Android 12+ ve kurulumu bu uygulama yaptıysa onaysız kurulabilir. */
    fun sessizKurulabilir(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return false
        if (!c.packageManager.canRequestPackageInstalls()) return false
        return runCatching {
            c.packageManager.getInstallSourceInfo(c.packageName).installingPackageName == c.packageName
        }.getOrDefault(false)
    }

    private fun enYeni(): Surum? {
        val repo = BuildConfig.GITHUB_REPO
        if (repo.isBlank()) return null
        return try {
            val con = URL("https://api.github.com/repos/$repo/releases/latest").openConnection() as HttpURLConnection
            con.setRequestProperty("Accept", "application/vnd.github+json")
            con.connectTimeout = 10_000
            con.readTimeout = 10_000
            val j = JSONObject(con.inputStream.bufferedReader().use { it.readText() })
            val numara = j.getString("tag_name").removePrefix("v").toIntOrNull() ?: return null
            val assets = j.getJSONArray("assets")
            var url: String? = null
            for (k in 0 until assets.length()) {
                val o = assets.getJSONObject(k)
                if (o.getString("name").endsWith(".apk")) url = o.getString("browser_download_url")
            }
            url?.let { Surum(numara, it, j.optString("body", "")) }
        } catch (e: Exception) {
            null
        }
    }

    /** APK'yı önbelleğe indirir (zaten inmişse tekrar indirmez). */
    private fun indir(c: Context, s: Surum): File? {
        val dosya = File(c.cacheDir, "guncelleme-${s.numara}.apk")
        if (dosya.exists() && dosya.length() > 0) return dosya
        return try {
            val gecici = File(c.cacheDir, "indiriliyor.apk")
            val con = URL(s.apkUrl).openConnection() as HttpURLConnection
            con.instanceFollowRedirects = true
            con.connectTimeout = 15_000
            con.readTimeout = 60_000
            con.inputStream.use { inp -> gecici.outputStream().use { inp.copyTo(it) } }
            c.cacheDir.listFiles()?.filter { it.name.startsWith("guncelleme-") }?.forEach { it.delete() }
            if (gecici.renameTo(dosya)) dosya else null
        } catch (e: Exception) {
            null
        }
    }

    private fun indirVeKur(c: Context, s: Surum, onYuz: Boolean) {
        if (calisiyor) return
        // Sessiz kurulum uygulamayı kapatır: ezan çalarken veya ekran açıkken yapma.
        if (!onYuz && (AdhanService.caliyor || MainActivity.onde)) return
        calisiyor = true
        try {
            val dosya = indir(c, s) ?: return
            if (!onYuz && (AdhanService.caliyor || MainActivity.onde)) return
            kur(c, dosya)
        } catch (e: Exception) {
            // bir sonraki kontrolde tekrar denenir
        } finally {
            calisiyor = false
        }
    }

    private fun kur(c: Context, dosya: File) {
        val yukleyici = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        if (Build.VERSION.SDK_INT >= 31) {
            params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = yukleyici.createSession(params)
        yukleyici.openSession(id).use { oturum ->
            oturum.openWrite("guncelleme.apk", 0, dosya.length()).use { out ->
                dosya.inputStream().use { it.copyTo(out) }
                oturum.fsync(out)
            }
            val sonuc = PendingIntent.getBroadcast(
                c, id, Intent(c, KurulumSonucu::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            )
            oturum.commit(sonuc.intentSender)
        }
    }

    fun bildir(c: Context, baslik: String, metin: String, tikla: PendingIntent) {
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(KANAL, "Güncelleme", NotificationManager.IMPORTANCE_DEFAULT))
        val n = Notification.Builder(c, KANAL)
            .setSmallIcon(R.drawable.ic_bildirim)
            .setContentTitle(baslik)
            .setContentText(metin)
            .setContentIntent(tikla)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(BILDIRIM_ID, n) }
    }

    private fun mesaj(a: Activity, m: String) = Toast.makeText(a, m, Toast.LENGTH_LONG).show()
}

/** Android'in kurulum sonucunu bildirdiği yer. */
class KurulumSonucu : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val onay = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_INTENT, Intent::class.java) ?: return
                onay.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                if (MainActivity.onde) {
                    runCatching { c.startActivity(onay) }
                } else {
                    val pi = PendingIntent.getActivity(c, 31, onay, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                    Updater.bildir(c, "Ezan Saati güncellemesi hazır", "Kurmak için dokun", pi)
                }
            }
            else -> Unit // başarılıysa uygulama yeni sürümle yeniden başlar; hata olursa sonraki kontrolde tekrar denenir
        }
    }
}

/** 6 saatte bir, internet varken güncelleme kontrolü. */
class GuncellemeIsi : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        thread {
            try { runCatching { Updater.arkaPlanKontrol(applicationContext) } } finally { jobFinished(p, false) }
        }
        return true
    }

    override fun onStopJob(p: JobParameters) = true

    companion object {
        private const val IS_ID = 77

        fun planla(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            if (js.getPendingJob(IS_ID) != null) return
            js.schedule(
                JobInfo.Builder(IS_ID, ComponentName(c, GuncellemeIsi::class.java))
                    .setRequiredNetworkType(JobInfo.NETWORK_TYPE_ANY)
                    .setPeriodic(6 * 60 * 60 * 1000L)
                    .setPersisted(true)
                    .build()
            )
        }
    }
}
