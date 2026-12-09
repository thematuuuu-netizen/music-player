package com.spike.glass.app.ui

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.text.font.FontFamily
import com.spike.glass.app.data.Song
import com.spike.glass.design.tokens.AppFontChoice
import com.spike.glass.design.tokens.MotionStyleChoice

val LocalAppFontFamily = compositionLocalOf<FontFamily> { FontFamily.SansSerif }
val LocalMotionStyle = compositionLocalOf { MotionStyleChoice.LIQUIDUM }

object AppThemeSupport {
    fun fontFamilyFor(choiceId: String): FontFamily = when (AppFontChoice.fromId(choiceId)) {
        AppFontChoice.SANS -> FontFamily.SansSerif
        AppFontChoice.SERIF -> FontFamily.Serif
        AppFontChoice.MONO -> FontFamily.Monospace
        AppFontChoice.DEFAULT -> FontFamily.Default
    }

    fun shareSong(context: Context, song: Song) {
        val text = "Listening to \"${song.title}\" by ${song.artist} (${song.album} • ${song.duration})"
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, song.title)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        val chooser = Intent.createChooser(sendIntent, "Share track").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(chooser) }
    }
}
