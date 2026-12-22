package com.ezanvakti.app

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context

/**
 * Saatte bir: konum değiştiyse vakitleri yeni yere göre günceller ve ezanı yeniden kurar.
 * (Uygulama hiç açılmasa da seyahatte vakitler doğru kalsın diye.)
 */
class KonumIsi : JobService() {
    override fun onStartJob(p: JobParameters): Boolean {
        guvenliThread {
            try {
                if (Konum.arkaPlandaKontrol(applicationContext)) Scheduler.planla(applicationContext)
            } finally {
                jobFinished(p, false)
            }
        }
        return true
    }

    override fun onStopJob(p: JobParameters) = true

    companion object {
        private const val IS_ID = 78

        fun planla(c: Context) {
            val js = c.getSystemService(JobScheduler::class.java) ?: return
            if (js.getPendingJob(IS_ID) != null) return
            js.schedule(
                JobInfo.Builder(IS_ID, ComponentName(c, KonumIsi::class.java))
                    .setPeriodic(60 * 60 * 1000L)
                    .setPersisted(true)
                    .build()
            )
        }
    }
}
