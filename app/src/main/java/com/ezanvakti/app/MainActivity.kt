package com.ezanvakti.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

class MainActivity : ComponentActivity() {

    /** Uygulama her öne geldiğinde artar; ekran verileri ve izin durumlarını yeniler. */
    private var tetik by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { Tema { AnaEkran(tetik) } }
        runCatching { KonumIsi.planla(this) }
        if (BuildConfig.GUNCELLEYICI) runCatching { Updater.kontrol(this, sessiz = true) }
    }

    override fun onResume() {
        super.onResume()
        onde = true
        tetik++
    }

    override fun onPause() {
        super.onPause()
        onde = false
    }

    override fun onStop() {
        super.onStop()
        // İndirilmiş güncelleme varsa uygulama arka plandayken sessizce kurulur.
        runCatching { Updater.arkaPlanda(this) }
    }

    companion object {
        /** Uygulama ekranda mı? (Ekrandayken sessiz güncelleme yapılmaz.) */
        @Volatile var onde = false
    }
}
