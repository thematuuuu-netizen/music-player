package com.spike.glass.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * The visual vocabulary every screen uses: headers, grouped settings cards,
 * rows, fields, states. Values come from [AppTokens]; nothing here invents a
 * dimension. Only plain surfaces — glass lives in the dock, mini-player and
 * Now Playing controls, never on lists.
 */

@Composable
fun PageHeader(title: String, trailing: (@Composable () -> Unit)? = null, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Row(
        modifier
            .fillMaxWidth()
            .padding(
                start = AppTokens.space16,
                end = AppTokens.space16,
                top = AppTokens.space8,
                bottom = AppTokens.space8,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(text = title, style = look.largeTitle, maxLines = 1, modifier = Modifier.weight(1f))
        trailing?.invoke()
    }
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    BasicText(
        text = text.uppercase(),
        style = look.section,
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = AppTokens.space32,
                end = AppTokens.space16,
                top = AppTokens.space20,
                bottom = AppTokens.space6,
            ),
    )
}

/** iOS-style grouped card; rows inside share the card's radius. */
@Composable
fun SettingsGroup(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val look = LocalLook.current
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = AppTokens.space16)
            .clip(RoundedCornerShape(AppTokens.radiusM))
            .background(look.group),
        content = content,
    )
}

private fun Modifier.rowDivider(color: Color, show: Boolean): Modifier =
    if (!show) this else drawBehind {
        val inset = AppTokens.space16.toPx()
        drawRect(
            color,
            topLeft = Offset(inset, size.height - 1f),
            size = Size(size.width - inset, 1f),
        )
    }

/** Base geometry of every settings row: touch target, divider, padding. */
private fun Modifier.rowSurface(showDivider: Boolean, color: Color): Modifier {
    val look = color
    return this
        .fillMaxWidth()
        .heightIn(min = AppTokens.rowHeight)
        .rowDivider(look, showDivider)
        .padding(horizontal = AppTokens.space16, vertical = AppTokens.space8)
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    showDivider: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    Row(
        modifier
            .rowSurface(showDivider, look.separator)
            .toggleable(
                value = checked,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = look.rowTitle)
            if (subtitle != null) BasicText(subtitle, style = look.rowSub)
        }
        SwitchVisual(checked)
    }
}

@Composable
fun SwitchVisual(checked: Boolean, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val track by animateColorAsState(
        if (checked) look.accent else Color(0x52787880),
        label = "switchTrack",
    )
    val thumb by animateDpAsState(if (checked) AppTokens.switchKnob else 0.dp, label = "switchThumb")
    Box(
        modifier
            .size(width = AppTokens.switchWidth, height = AppTokens.switchHeight)
            .clip(CircleShape)
            .background(track)
            .padding(AppTokens.space2),
    ) {
        Box(
            Modifier
                .padding(start = thumb)
                .size(AppTokens.switchKnob)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
fun OptionRow(
    title: String,
    subtitle: String?,
    selected: Boolean,
    showDivider: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    Row(
        modifier
            .rowSurface(showDivider, look.separator)
            .selectable(
                selected = selected,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(title, style = look.rowTitle)
            if (subtitle != null) BasicText(subtitle, style = look.rowSub)
        }
        if (selected) {
            Image(
                imageVector = AppIcons.Check,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.accent),
                modifier = Modifier.size(AppTokens.glyphSmall),
            )
        }
    }
}

/** A tappable row with a leading glyph and a trailing chevron or value. */
@Composable
fun ActionRow(
    title: String,
    icon: ImageVector?,
    showDivider: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: String? = null,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    val tint = if (enabled) look.accent else look.secondary
    Row(
        modifier
            .rowSurface(showDivider, look.separator)
            .then(if (enabled) Modifier.plainClickable(label = title, onClick = onClick) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Image(
                imageVector = icon,
                contentDescription = null,
                colorFilter = ColorFilter.tint(tint),
                modifier = Modifier.size(AppTokens.glyphSmall),
            )
            Spacer(Modifier.width(AppTokens.space12))
        }
        Column(Modifier.weight(1f)) {
            BasicText(
                title,
                style = if (enabled) look.rowTitle else look.rowTitle.copy(color = look.secondary),
            )
            if (subtitle != null) BasicText(subtitle, style = look.rowSub)
        }
        if (trailing != null) {
            BasicText(trailing, style = look.rowSub)
            Spacer(Modifier.width(AppTokens.space8))
        }
        if (enabled) {
            Image(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.secondary),
                modifier = Modifier.size(AppTokens.glyphSmall),
            )
        }
    }
}

/** A plain (non-glass) button used inside sheets and empty states. */
@Composable
fun PlainButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    filled: Boolean = true,
) {
    val look = LocalLook.current
    Box(
        modifier
            .heightIn(min = AppTokens.minTouch)
            .clip(RoundedCornerShape(AppTokens.radiusM))
            .background(if (filled) look.accent else Color.Transparent)
            .border(
                Dp.Hairline,
                if (filled) Color.Transparent else look.separator,
                RoundedCornerShape(AppTokens.radiusM),
            )
            .plainClickable(label = label, onClick = onClick)
            .padding(horizontal = AppTokens.space20, vertical = AppTokens.space12),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(label, style = look.rowTitle.copy(color = if (filled) Color.White else look.primary))
    }
}

/** Designed empty state: a glyph, a title, a hint. Never a bare "0 items". */
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    hint: String,
    modifier: Modifier = Modifier,
) {
    val look = LocalLook.current
    Column(
        modifier.fillMaxWidth().padding(AppTokens.space32),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(AppTokens.space8),
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(look.secondary),
            modifier = Modifier.size(AppTokens.smallArtwork),
        )
        BasicText(title, style = look.titleMedium)
        BasicText(hint, style = look.rowSub)
    }
}

/** Loading skeleton for lists; static bars, no shimmer shader, no ticker. */
@Composable
fun SkeletonRows(count: Int, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    Column(modifier.fillMaxWidth()) {
        repeat(count) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(AppTokens.songRowHeight)
                    .padding(horizontal = AppTokens.space16),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .size(AppTokens.minTouch)
                        .clip(RoundedCornerShape(AppTokens.radiusXS))
                        .background(look.group),
                )
                Spacer(Modifier.width(AppTokens.space12))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(AppTokens.space6)) {
                    Box(
                        Modifier
                            .fillMaxWidth(0.6f)
                            .height(AppTokens.space12)
                            .clip(RoundedCornerShape(AppTokens.radiusXS))
                            .background(look.group),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth(0.35f)
                            .height(AppTokens.space8)
                            .clip(RoundedCornerShape(AppTokens.radiusXS))
                            .background(look.group),
                    )
                }
            }
        }
    }
}

/** One line of secondary text clamped to a single row. */
@Composable
fun SingleLineText(text: String, style: androidx.compose.ui.text.TextStyle, modifier: Modifier = Modifier) {
    BasicText(text = text, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
