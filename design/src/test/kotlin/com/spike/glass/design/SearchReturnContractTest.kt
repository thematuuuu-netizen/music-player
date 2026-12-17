package com.spike.glass.design

import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue

/** Guards the requested Songs → Albums → Artists search grouping and exact-return ownership. */
class SearchReturnContractTest {
    private fun repoRoot(): File = generateSequence(File(".").absoluteFile) { it.parentFile }
        .firstOrNull { File(it, "settings.gradle.kts").exists() }
        ?: error("repo root not found")

    private fun mainActivity() = File(
        repoRoot(),
        "app/src/main/kotlin/com/spike/glass/app/MainActivity.kt",
    ).readText()

    private fun searchPanel() = File(
        repoRoot(),
        "app/src/main/kotlin/com/spike/glass/app/ui/ChromeAndSettingsOverlays.kt",
    ).readText()

    @Test
    fun searchGroupsKeepRequestedOrderAndStableCategories() {
        val source = searchPanel().substringAfter("fun SearchOverlayPanel(")
            .substringBefore("private fun SearchGroupLabel")
        val songs = source.indexOf("sr_songs_lbl")
        val albums = source.indexOf("sr_albums_lbl")
        val artists = source.indexOf("sr_artists_lbl")
        val playlists = source.indexOf("sr_pl_lbl")
        assertTrue(songs >= 0 && albums > songs && artists > albums && playlists > artists)
        assertTrue(source.contains("if (query.isEmpty()) songs.take(12)"), "empty query keeps quick songs")
        assertTrue(source.contains("matchedSongs.size"), "song group reports result count")
    }

    @Test
    fun searchQueryAndGroupedScrollOutliveNowPlayingLayer() {
        val main = mainActivity()
        val parent = main.substringAfter("private fun BackdropCoordinatorAndContent(")
            .substringBefore("@Composable\nprivate fun GlassChromeLayer")
        val rememberQuery = parent.indexOf("val searchQueryState = rememberTextFieldState()")
        val nowPlayingBoundary = parent.indexOf("if (!state.nowPlayingOpen || state.nowPlayingTransitionActive)")
        assertTrue(rememberQuery >= 0 && nowPlayingBoundary > rememberQuery)
        assertTrue(parent.contains("val searchListState = rememberLazyListState()"))
        assertTrue(parent.contains("queryState = searchQueryState"))
        assertTrue(parent.contains("listState = searchListState"))
    }

    @Test
    fun backCollapsesNowPlayingBeforeSearchAndReturnsFromSearchResultDetail() {
        val main = mainActivity()
        val handler = main.substringAfter("BackHandler(").substringBefore("val anyModalOpen")
        val collapse = handler.indexOf("state.nowPlayingOpen -> state.nowPlayingOpen = false")
        val dismissSearch = handler.indexOf("state.searchOpen -> {")
        assertTrue(collapse >= 0 && dismissSearch > collapse)
        assertTrue(handler.contains("state.detailRoute != DetailRoute.None && state.detailOpenedFromSearch"))
        assertTrue(handler.contains("state.detailRoute = state.searchOriginDetailRoute ?: DetailRoute.None"))
        assertTrue(handler.contains("state.searchOpen = true"))
    }
}
