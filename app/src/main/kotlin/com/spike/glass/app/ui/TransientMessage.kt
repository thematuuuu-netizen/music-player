package com.spike.glass.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook
import kotlinx.coroutines.delay

/** A short, plain message: no glass, no Material Snackbar. */
@Composable
fun TransientMessage(message: String?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        val look = LocalLook.current
        Box(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = AppTokens.space32)
                .clip(RoundedCornerShape(AppTokens.radiusM))
                .background(if (look.dark) Color(0xFF2C2C2E) else Color(0xFF3A3A3C))
                .padding(horizontal = AppTokens.space16, vertical = AppTokens.space12),
            contentAlignment = Alignment.Center,
        ) {
            BasicText(message.orEmpty(), style = look.rowSub.copy(color = Color.White))
        }
    }
}

/** One-shot message helper: set [text], it clears itself after [millis]. */
@Composable
fun rememberTransient(): MutableState<String?> {
    return remember { androidx.compose.runtime.mutableStateOf<String?>(null) }
}

@Composable
fun AutoClearMessage(state: MutableState<String?>, millis: Long = 1800) {
    val current = state.value
    LaunchedEffect(current) {
        if (current != null) {
            delay(millis)
            state.value = null
        }
    }
}
