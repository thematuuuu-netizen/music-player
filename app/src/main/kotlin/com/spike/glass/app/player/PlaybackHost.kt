package com.spike.glass.app.player

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect

/**
 * Drives the mock playhead. The loop exists **only while playing**: when
 * paused (the default, and the at-rest state) no frame is requested, so the
 * app draws nothing at rest and no ticker survives.
 *
 * This is the only place progress advances. It is a mock because the app has
 * no audio engine; a real engine's position callback would replace it.
 */
@Composable
fun MockPlayhead(state: PlaybackState, frameSeconds: Float = MOCK_FRAME_SECONDS) {
    LaunchedEffect(state, state.playing) {
        if (!state.playing) return@LaunchedEffect
        while (true) {
            androidx.compose.runtime.withFrameNanos { }
            state.advance(frameSeconds)
        }
    }
}

/** 60 Hz nominal step; the mock playhead is not a real clock. */
private const val MOCK_FRAME_SECONDS = 1f / 60f
