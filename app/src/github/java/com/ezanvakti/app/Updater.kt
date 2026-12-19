package com.ezanvakti.app

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * GitHub Releases'tan yeni sürüm kontrolü.
 * Release etiketi "v<numara>" biçimindedir (ör. v12) ve içinde bir .apk dosyası bulunur.
 * Play Store sürümünde bu dosya ve REQUEST_INSTALL_PACKAGES izni kaldırılmalıdır.
 */
object Updater {

    fun kontrol(a: Activity, sessiz: Boolean) {
        val repo = BuildConfig.GITHUB_REPO
        if (repo.isBlank()) {
            if (!sessiz) mesaj(a, "Bu sürümde güncelleme adresi yok (yerel derleme).")
            return
        }
        Thread {
            try {
                val con = URL("https://api.github.com/repos/$repo/releases/latest")
                    .openConnection() as HttpURLConnection
                con.setRequestProperty("Accept", "application/vnd.github+json")
                con.connectTimeout = 8000
                con.readTimeout = 8000
                val j = JSONObject(con.inputStream.bufferedReader().use { it.readText() })

                val surum = j.getString("tag_name").removePrefix("v").toIntOrNull() ?: return@Thread
                val assets = j.getJSONArray("assets")
                var apkUrl: String? = null
                for (k in 0 until assets.length()) {
                    val o = assets.getJSONObject(k)
                    if (o.getString("name").endsWith(".apk")) apkUrl = o.getString("browser_download_url")
                }
                val notlar = j.optString("body", "").take(500)

                a.runOnUiThread {
                    if (a.isFinishing) return@runOnUiThread
                    if (surum > BuildConfig.VERSION_CODE && apkUrl != null) {
                        AlertDialog.Builder(a)
                            .setTitle("Güncelleme var")
                            .setMessage("Yeni sürüm: $surum\nYüklü sürüm: ${BuildConfig.VERSION_CODE}\n\n$notlar")
                            .setPositiveButton("Güncelle") { _, _ -> indirVeKur(a, apkUrl) }
                            .setNegativeButton("Sonra", null)
                            .show()
                    } else if (!sessiz) {
                        mesaj(a, "Uygulama güncel.")
                    }
                }
            } catch (e: Exception) {
                if (!sessiz) a.runOnUiThread { mesaj(a, "Güncelleme kontrol edilemedi.") }
            }
        }.start()
    }

    private fun indirVeKur(a: Activity, url: String) {
        if (!a.packageManager.canRequestPackageInstalls()) {
            mesaj(a, "Açılan ekranda bu uygulamaya izin verin, sonra tekrar Güncelle'ye basın.")
            a.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${a.packageName}"))
            )
            return
        }
        mesaj(a, "Güncelleme indiriliyor…")
        Thread {
            try {
                val dosya = File(a.cacheDir, "guncelleme.apk")
                val con = URL(url).openConnection() as HttpURLConnection
                con.instanceFollowRedirects = true
                con.inputStream.use { inp -> dosya.outputStream().use { inp.copyTo(it) } }

                val uri = FileProvider.getUriForFile(a, "${a.packageName}.files", dosya)
                a.runOnUiThread {
                    a.startActivity(
                        Intent(Intent.ACTION_VIEW)
                            .setDataAndType(uri, "application/vnd.android.package-archive")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    )
                }
            } catch (e: Exception) {
                a.runOnUiThread { mesaj(a, "İndirme başarısız: ${e.message}") }
            }
        }.start()
    }

    private fun mesaj(a: Activity, m: String) = Toast.makeText(a, m, Toast.LENGTH_LONG).show()
}
