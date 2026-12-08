package com.spike.glass.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.settings.SettingsRepository

class MainActivity : ComponentActivity() {

    private var launchConfig by mutableStateOf(SpikeLaunchConfig.EMPTY)

    override fun onCreate(savedInstanceState: Bundle?) {
        // First thing in the process that can fail: install the crash capture
        // before any Compose, shader or DataStore work. See CrashCapture.
        com.spike.glass.app.CrashCapture.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        launchConfig = SpikeLaunchConfig.from(intent)

        // ساخت ۵۰۰۰ آهنگ ساختگی خارج از main thread؛ اگر UI زودتر بخواهد، lazy منتظر می‌ماند.
        Thread({ SyntheticLibrary.songs }, "library-warm").start()

        val repository = SettingsRepository(applicationContext)
        setContent { GlassSpikeApp(repository, launchConfig) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        launchConfig = SpikeLaunchConfig.from(intent)
    }
}
