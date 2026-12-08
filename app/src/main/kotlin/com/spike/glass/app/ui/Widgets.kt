package com.spike.glass.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.AppTokens
import com.spike.glass.app.theme.LocalLook

/**
 * Search field on foundation's BasicTextField; the touch area stays at least
 * [AppTokens.minTouch] tall while the visible pill uses the radius scale.
 */
@Composable
fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "Search",
) {
    val look = LocalLook.current
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = look.body,
        cursorBrush = SolidColor(look.accent),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        modifier = modifier.fillMaxWidth().heightIn(min = AppTokens.minTouch),
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = AppTokens.minTouch),
                contentAlignment = Alignment.Center,
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(AppTokens.barHeight)
                        .clip(RoundedCornerShape(AppTokens.radiusS))
                        .background(look.fieldBg)
                        .padding(horizontal = AppTokens.space12),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Image(
                        imageVector = AppIcons.Search,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(look.secondary),
                        modifier = Modifier.size(AppTokens.glyphSmall),
                    )
                    Spacer(Modifier.width(AppTokens.space8))
                    Box(Modifier.weight(1f)) {
                        if (value.isEmpty()) BasicText(placeholder, style = look.placeholder)
                        inner()
                    }
                }
            }
        },
    )
}

/** Click without ripple or overlay, with a role and a label for TalkBack. */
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
