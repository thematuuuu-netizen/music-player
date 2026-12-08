package com.spike.glass.app.showcase

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.data.rememberCoverPool
import com.spike.glass.app.theme.AppTheme

/**
 * DEBUG-ONLY component showcase (Phase 1). Renders every design-system
 * component in light and dark, at three viewport sizes, so a visual change can
 * be compared screenshot-to-screenshot before it reaches a phone.
 *
 * This class lives in `src/debug` only: `assembleRelease` and
 * `assembleBenchmark` do not compile this source set, and the debug manifest
 * declares the activity, so a release APK can neither launch nor contain it.
 */
class ShowcaseActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            AppTheme {
                val covers: CoverPool = rememberCoverPool()
                androidx.compose.foundation.layout.Box {
                    com.spike.glass.app.theme.ProvideLook(dark = false) {
                        ShowcaseScreen(covers = covers)
                    }
                    // Debug-only frame meter (never compiled into release).
                    com.spike.glass.app.debug.FrameJankMeter(
                        modifier = androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.TopEnd),
                    )
                }
            }
        }
    }
}
