package com.spike.glass.app.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import com.spike.glass.design.glass.GlassPalette

/**
 * Colour and text styles in one place. TextStyles are built once per theme so
 * scrolling allocates nothing; sizes and weights come from the token scale in
 * `docs/design-tokens.md`.
 */
@Immutable
class AppLook(
    val dark: Boolean,
    val background: Color,
    val primary: Color,
    val secondary: Color,
    val separator: Color,
    val accent: Color,
    val fieldBg: Color,
    val group: Color,
    val glass: GlassPalette,
    val largeTitle: TextStyle,
    val titleLarge: TextStyle,
    val titleMedium: TextStyle,
    val rowTitle: TextStyle,
    val rowSub: TextStyle,
    val body: TextStyle,
    val bodyMedium: TextStyle,
    val placeholder: TextStyle,
    val section: TextStyle,
    val micro: TextStyle,
    val tabLabel: TextStyle,
    val tabLabelSelected: TextStyle,
    val artistName: TextStyle,
)

val LocalLook = staticCompositionLocalOf<AppLook> { error("AppLook not provided") }

@Composable
fun AppTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val look = remember(dark) { buildLook(dark) }
    CompositionLocalProvider(LocalLook provides look, content = content)
}

/** Forces one look (light or dark) for the debug showcase's side-by-side rows. */
@Composable
fun ProvideLook(dark: Boolean, content: @Composable () -> Unit) {
    val look = remember(dark) { buildLook(dark) }
    CompositionLocalProvider(LocalLook provides look, content = content)
}

private fun buildLook(dark: Boolean): AppLook {
    val primary = if (dark) Color.White else Color.Black
    val secondary = Color(0xFF8E8E93)
    val accent = Color(0xFFFA243C)
    return AppLook(
        dark = dark,
        background = if (dark) Color.Black else Color.White,
        primary = primary,
        secondary = secondary,
        separator = if (dark) Color(0x24FFFFFF) else Color(0x1F000000),
        accent = accent,
        fieldBg = if (dark) Color(0x3D767680) else Color(0x1F767680),
        group = if (dark) Color(0xFF1C1C1E) else Color(0xFFF2F2F7),
        glass = if (dark) GlassPalette.Dark else GlassPalette.Light,
        largeTitle = TextStyle(color = primary, fontSize = 34.sp, fontWeight = FontWeight.Bold),
        titleLarge = TextStyle(color = primary, fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
        titleMedium = TextStyle(color = primary, fontSize = 17.sp, fontWeight = FontWeight.SemiBold),
        rowTitle = TextStyle(color = primary, fontSize = 16.sp),
        rowSub = TextStyle(color = secondary, fontSize = 13.sp),
        body = TextStyle(color = primary, fontSize = 16.sp),
        bodyMedium = TextStyle(color = primary, fontSize = 15.sp),
        placeholder = TextStyle(color = secondary, fontSize = 16.sp),
        section = TextStyle(color = secondary, fontSize = 13.sp, fontWeight = FontWeight.Medium),
        micro = TextStyle(color = secondary, fontSize = 11.sp, fontWeight = FontWeight.Medium),
        tabLabel = TextStyle(color = secondary, fontSize = 10.sp, fontWeight = FontWeight.Medium),
        tabLabelSelected = TextStyle(color = accent, fontSize = 10.sp, fontWeight = FontWeight.Medium),
        artistName = TextStyle(color = primary, fontSize = 13.sp, textAlign = TextAlign.Center),
    )
}
