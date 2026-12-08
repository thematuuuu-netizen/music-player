package com.spike.glass.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

/** Minimal launch shell; product UI is rebuilt in the later checklist phases. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Capture failures before Activity, Compose, or shader initialization.
        CrashCapture.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { }
    }
}
