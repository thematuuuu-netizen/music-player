package com.spike.glass.app

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.unit.dp
import com.spike.glass.app.data.rememberCoverPool
import com.spike.glass.app.settings.SettingsRepository
import com.spike.glass.app.settings.SpikeSettings
import com.spike.glass.app.theme.AppTheme
import com.spike.glass.app.theme.LocalLook
import com.spike.glass.app.ui.AppTab
import com.spike.glass.app.ui.ArtistsScreen
import com.spike.glass.app.ui.SettingsScreen
import com.spike.glass.app.ui.SongsScreen
import com.spike.glass.app.ui.dock.DockMetrics
import com.spike.glass.app.ui.dock.GlassDock
import com.spike.glass.app.ui.rememberSettingsScroll
import com.spike.glass.design.glass.rememberGlassBackend
import com.spike.glass.design.quality.rememberGlassRuntime
import kotlinx.coroutines.launch

@Composable
fun GlassSpikeApp(repository: SettingsRepository, launch: SpikeLaunchConfig) {
    AppTheme {
        val look = LocalLook.current
        val flow = remember(repository) { repository.settings }
        val loaded by flow.collectAsState(initial = null)
        val settings = loaded
        if (settings == null) {
            Box(Modifier.fillMaxSize().background(look.background))
        } else {
            AppContent(repository, settings, launch)
        }
    }
}

@OptIn(ExperimentalComposeUiApi::class, ExperimentalFoundationApi::class)
@Composable
private fun AppContent(repository: SettingsRepository, settings: SpikeSettings, launch: SpikeLaunchConfig) {
    val look = LocalLook.current
    val scope = rememberCoroutineScope()

    val variant = launch.variant ?: settings.variant
    val backend = rememberGlassBackend(variant)
    val runtime = rememberGlassRuntime(setting = settings.quality, forcedTier = launch.forcedTier)
    val glassSource = remember(backend) { backend.glassSource() }

    // حالت هر تب بالاتر از when(tab) نگه داشته می‌شود؛ تب مخفی هیچ چیزی compose نمی‌کند.
    var tab by rememberSaveable { mutableStateOf(launch.startTab ?: AppTab.Songs) }
    var query by rememberSaveable { mutableStateOf("") }
    val songsState = rememberLazyListState()
    val artistsState = rememberLazyGridState()
    val settingsScroll = rememberSettingsScroll()
    val covers = rememberCoverPool()

    val top = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val bottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val pagePadding = PaddingValues(top = top + 8.dp, bottom = DockMetrics.ContentHeight + bottom + 8.dp)

    Box(Modifier.fillMaxSize().semantics { testTagsAsResourceId = true }) {
        // فقط یک glassSource: ظرف صفحه‌ها. پس‌زمینه بعد از آن می‌آید تا در capture بیفتد.
        Box(Modifier.fillMaxSize().then(glassSource).background(look.background)) {
            when (tab) {
                AppTab.Songs -> SongsScreen(
                    state = songsState,
                    query = query,
                    onQueryChange = { query = it },
                    covers = covers,
                    contentPadding = pagePadding,
                )
                AppTab.Artists -> ArtistsScreen(
                    state = artistsState,
                    covers = covers,
                    contentPadding = pagePadding,
                )
                AppTab.Settings -> SettingsScreen(
                    settings = settings,
                    activeVariant = variant,
                    variantLockedByIntent = launch.variant != null,
                    scroll = settingsScroll,
                    contentPadding = pagePadding,
                    onQuality = { scope.launch { repository.setQuality(it) } },
                    onShowTabLabels = { scope.launch { repository.setShowTabLabels(it) } },
                    onVariant = { scope.launch { repository.setVariant(it) } },
                )
            }
        }
        // داک خارج از ظرف منبع است تا خودش را capture نکند.
        GlassDock(
            backend = backend,
            runtime = runtime,
            covers = covers,
            selected = tab,
            showLabels = settings.showTabLabels,
            onSelect = { tab = it },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    }
}
