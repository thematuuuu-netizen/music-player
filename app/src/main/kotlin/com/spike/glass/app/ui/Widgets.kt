package com.spike.glass.app.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.LocalLook

@Composable
fun PageHeader(title: String, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    BasicText(
        text = title,
        style = look.largeTitle,
        modifier = modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
}

/** SearchField روی BasicTextField فوندیشن؛ ناحیه لمس حداقل ۴۸dp. */
@Composable
fun SearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = look.body,
        cursorBrush = SolidColor(look.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp),
        decorationBox = { inner ->
            Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = Alignment.Center) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(look.fieldBg)
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        imageVector = AppIcons.Search,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(look.secondary),
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) BasicText("Search songs", style = look.placeholder)
                        inner()
                    }
                }
            }
        },
    )
}

@Composable
fun SectionLabel(text: String) {
    val look = LocalLook.current
    BasicText(
        text = text.uppercase(),
        style = look.section,
        modifier = Modifier.fillMaxWidth().padding(start = 32.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
    )
}

/** گروه گرد به سبک تنظیمات iOS. */
@Composable
fun SettingsGroup(content: @Composable () -> Unit) {
    val look = LocalLook.current
    androidx.compose.foundation.layout.Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(look.group),
    ) { content() }
}

private fun Modifier.rowDivider(color: Color, show: Boolean): Modifier =
    if (!show) this else drawBehind {
        val inset = 16.dp.toPx()
        drawRect(color, topLeft = Offset(inset, size.height - 1f), size = Size(size.width - inset, 1f))
    }

@Composable
fun ToggleRow(title: String, checked: Boolean, showDivider: Boolean, onCheckedChange: (Boolean) -> Unit) {
    val look = LocalLook.current
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .toggleable(
                value = checked,
                interactionSource = source,
                indication = null,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            )
            .rowDivider(look.separator, showDivider)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicText(title, style = look.rowTitle, modifier = Modifier.weight(1f))
        SwitchVisual(checked)
    }
}

@Composable
private fun SwitchVisual(checked: Boolean) {
    val track by animateColorAsState(
        if (checked) Color(0xFF34C759) else Color(0x52787880),
        label = "switchTrack",
    )
    val thumb by animateDpAsState(if (checked) 20.dp else 0.dp, label = "switchThumb")
    Box(
        Modifier
            .size(width = 51.dp, height = 31.dp)
            .clip(CircleShape)
            .background(track)
            .padding(2.dp),
    ) {
        Box(
            Modifier
                .offset { IntOffset(thumb.roundToPx(), 0) }
                .size(27.dp)
                .background(Color.White, CircleShape),
        )
    }
}

@Composable
fun OptionRow(title: String, subtitle: String?, selected: Boolean, showDivider: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    val source = remember { MutableInteractionSource() }
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .selectable(
                selected = selected,
                interactionSource = source,
                indication = null,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .rowDivider(look.separator, showDivider)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        androidx.compose.foundation.layout.Column(Modifier.weight(1f)) {
            BasicText(title, style = look.rowTitle)
            if (subtitle != null) BasicText(subtitle, style = look.rowSub)
        }
        if (selected) {
            Image(
                imageVector = AppIcons.Check,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.accent),
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** کلیک بدون ripple/overlay، با نقش و برچسب برای TalkBack. */
@Composable
fun Modifier.plainClickable(label: String, role: Role = Role.Button, onClick: () -> Unit): Modifier {
    val source = remember { MutableInteractionSource() }
    return clickable(
        interactionSource = source,
        indication = null,
        role = role,
        onClickLabel = label,
        onClick = onClick,
    )
}
