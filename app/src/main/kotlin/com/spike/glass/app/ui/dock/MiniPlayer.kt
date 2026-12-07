package com.spike.glass.app.ui.dock

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.CoverPool
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.plainClickable

private val tracks = listOf(
    "Neon Harbor" to "Aster Vale",
    "Silent Orbit" to "Nova Reed",
    "Golden Echo" to "Milo Hart",
    "Lunar Parade" to "Iris Lowe",
    "Velvet Signal" to "Kai Frost",
    "Distant River" to "Wren Quinn",
)

/** فقط ظاهری: وضعیت پخش و آهنگ فعلی محلی است و فقط همین composable را دوباره می‌سازد. */
@Composable
fun MiniPlayer(covers: CoverPool, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    var playing by remember { mutableStateOf(false) }
    var index by remember { mutableIntStateOf(0) }
    val track = tracks[index]

    Row(
        modifier.padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            bitmap = covers.covers[(index * 5 + 3) % covers.covers.size],
            contentDescription = null,
            modifier = Modifier.size(CoverPool.COVER_DP.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            BasicText(track.first, style = look.rowTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
            BasicText(track.second, style = look.rowSub, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(
            Modifier
                .size(48.dp)
                .plainClickable(label = if (playing) "Pause" else "Play") { playing = !playing }
                .semantics { contentDescription = if (playing) "Pause" else "Play" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = if (playing) AppIcons.Pause else AppIcons.Play,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.primary),
                modifier = Modifier.size(28.dp),
            )
        }
        Box(
            Modifier
                .size(48.dp)
                .plainClickable(label = "Next") { index = (index + 1) % tracks.size }
                .semantics { contentDescription = "Next" },
            contentAlignment = Alignment.Center,
        ) {
            Image(
                imageVector = AppIcons.Next,
                contentDescription = null,
                colorFilter = ColorFilter.tint(look.primary),
                modifier = Modifier.size(28.dp),
            )
        }
    }
}
