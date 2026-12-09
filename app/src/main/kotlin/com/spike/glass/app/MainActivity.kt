package com.spike.glass.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Minimal, non-blank launch shell; product UI is rebuilt in later phases. */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        // Capture failures before Activity, Compose, or shader initialization.
        CrashCapture.install(this)
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val background = colorResource(R.color.launch_background)
            val foreground = colorResource(R.color.launch_foreground)
            Box(
                modifier = Modifier.fillMaxSize().background(background),
                contentAlignment = Alignment.Center,
            ) {
                BasicText(
                    text = stringResource(R.string.app_name),
                    style = TextStyle(
                        color = foreground,
                        // 24sp is in docs/specs/design-tokens.json's typeSp scale.
                        fontSize = 24.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
            }
        }
    }
}
