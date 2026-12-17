package com.spike.glass.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideIn
import androidx.compose.animation.slideOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.spring
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldDecorator
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.spike.glass.app.data.Album
import com.spike.glass.app.data.Artist
import com.spike.glass.app.data.CoverLoader
import com.spike.glass.app.data.Song
import com.spike.glass.app.data.SyntheticLibrary
import com.spike.glass.app.glass.LocalGlassThemeEnv
import com.spike.glass.app.glass.strictIconInk
import com.spike.glass.app.icons.AppIcons
import com.spike.glass.design.player.UserPlaylist
import com.spike.glass.design.tokens.AppColorTokens
import com.spike.glass.design.tokens.DesignTokens
import com.spike.glass.design.tokens.GlassTab

internal class TunedLinearBrush(
    private val colors: List<Color>,
    private val stops: List<Float>,
    private val startX: Float,
    private val startY: Float,
    private val endX: Float,
    private val endY: Float,
) : ShaderBrush() {
    override fun createShader(size: Size): Shader {
        val safeWidth = size.width.coerceAtLeast(1f)
        val safeHeight = size.height.coerceAtLeast(1f)
        return LinearGradientShader(
            from = Offset(safeWidth * startX, safeHeight * startY),
            to = Offset(safeWidth * endX, safeHeight * endY),
            colors = colors,
            colorStops = stops,
            tileMode = TileMode.Clamp,
        )
    }
}

sealed interface DetailRoute {
    data object None : DetailRoute
    data class AlbumDetail(val albumId: Int) : DetailRoute
    data class ArtistDetail(val artistId: Int) : DetailRoute
    data class PlaylistDetail(val playlistId: String) : DetailRoute
}

private data class LibraryScreenTarget(val tab: GlassTab, val route: DetailRoute) {
    val saveKey: String
        get() = when (val detail = route) {
            DetailRoute.None -> "library_${tab.name}"
            is DetailRoute.AlbumDetail -> "album_${detail.albumId}"
            is DetailRoute.ArtistDetail -> "artist_${detail.artistId}"
            is DetailRoute.PlaylistDetail -> "playlist_${detail.playlistId}"
        }
}

enum class SongSortOrder(val label: String) {
    DEFAULT("Default"),
    TITLE("Title"),
    ARTIST("Artist"),
    ARTWORK("With Art"),
}

@Composable
fun LibraryScreenHost(
    selectedTab: GlassTab,
    detailRoute: DetailRoute,
    onOpenDetail: (DetailRoute) -> Unit,
    onCloseDetail: () -> Unit,
    songs: List<Song>,
    albums: List<Album>,
    artists: List<Artist>,
    playlists: List<UserPlaylist>,
    favoriteSongIds: Set<Int>,
    coverOverrides: Map<Int, Int>,
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onPlaySong: (Song, List<Song>) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenSongMore: (Song) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveFromPlaylist: (String, Int) -> Unit,
    onMovePlaylistSong: (String, Int, Int) -> Unit,
    onOpenAddTrackToPlaylist: (String) -> Unit,
    isRealLibrary: Boolean = true,
    hasAudioPermission: Boolean = true,
    onGrantAudioPermission: () -> Unit = {},
    onRescanLibrary: () -> Unit = {},
    titleOverrides: Map<Int, String> = emptyMap(),
    artistOverrides: Map<Int, String> = emptyMap(),
) {
    val bg = Color(tokens.backgroundArgb)
    val overscrollScope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val overscroll = remember(density) { SongListOverScrollState(overscrollScope, density) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { overscroll.setViewport(it.width, it.height) }
            .nestedScroll(overscroll)
            .clipToBounds()
            .graphicsLayer {
                translationX = overscroll.displayOffsetPx.x
                translationY = overscroll.displayOffsetPx.y
            }
            .background(bg),
    ) {
        val stateHolder = rememberSaveableStateHolder()
        val target = LibraryScreenTarget(selectedTab, detailRoute)
        CompositionLocalProvider(LocalOverscrollFactory provides null) {
            AnimatedContent(
            targetState = target,
            modifier = Modifier.fillMaxSize(),
            transitionSpec = {
                val direction = if (targetState.tab.ordinal >= initialState.tab.ordinal) 1 else -1
                val motion = spring<Float>(dampingRatio = 0.86f, stiffness = 610f)
                val offsetMotion = spring<IntOffset>(dampingRatio = 0.86f, stiffness = 610f)
                (slideIn(
                    initialOffset = { size -> IntOffset(direction * (size.width / 40), 0) },
                    animationSpec = offsetMotion,
                ) + fadeIn(animationSpec = motion) +
                    scaleIn(initialScale = 0.985f, animationSpec = motion)) togetherWith
                    (slideOut(
                        targetOffset = { size -> IntOffset(-direction * (size.width / 40), 0) },
                        animationSpec = offsetMotion,
                    ) + fadeOut(animationSpec = motion))
            },
            label = "Library page transition",
        ) { page ->
            stateHolder.SaveableStateProvider(page.saveKey) {
                when (val route = page.route) {
            is DetailRoute.AlbumDetail -> {
                val album = albums.firstOrNull { it.id == route.albumId }
                if (album != null) {
                    AlbumDetailView(
                        album = album,
                        allSongs = songs,
                        coverOverrides = coverOverrides,
                        titleOverrides = titleOverrides,
                        artistOverrides = artistOverrides,
                        favoriteSongIds = favoriteSongIds,
                        loadedSongId = loadedSongId,
                        isPlaying = isPlaying,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onBack = onCloseDetail,
                        onPlaySong = onPlaySong,
                        onShuffleSongs = onShuffleSongs,
                        onToggleFavorite = onToggleFavorite,
                        onOpenSongMore = onOpenSongMore,
                    )
                }
            }
            is DetailRoute.ArtistDetail -> {
                val artist = artists.firstOrNull { it.id == route.artistId }
                if (artist != null) {
                    ArtistDetailView(
                        artist = artist,
                        allSongs = songs,
                        allAlbums = albums,
                        coverOverrides = coverOverrides,
                        titleOverrides = titleOverrides,
                        artistOverrides = artistOverrides,
                        favoriteSongIds = favoriteSongIds,
                        loadedSongId = loadedSongId,
                        isPlaying = isPlaying,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onBack = onCloseDetail,
                        onOpenAlbum = { onOpenDetail(DetailRoute.AlbumDetail(it.id)) },
                        onPlaySong = onPlaySong,
                        onShuffleSongs = onShuffleSongs,
                        onToggleFavorite = onToggleFavorite,
                        onOpenSongMore = onOpenSongMore,
                    )
                }
            }
            is DetailRoute.PlaylistDetail -> {
                val playlist = playlists.firstOrNull { it.id == route.playlistId }
                if (playlist != null) {
                    PlaylistDetailView(
                        playlist = playlist,
                        allSongs = songs,
                        coverOverrides = coverOverrides,
                        titleOverrides = titleOverrides,
                        artistOverrides = artistOverrides,
                        loadedSongId = loadedSongId,
                        isPlaying = isPlaying,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onBack = onCloseDetail,
                        onPlaySong = onPlaySong,
                        onShuffleSongs = onShuffleSongs,
                        onAddTracks = { onOpenAddTrackToPlaylist(playlist.id) },
                        onRemoveAt = { idx -> onRemoveFromPlaylist(playlist.id, idx) },
                        onMove = { from, to -> onMovePlaylistSong(playlist.id, from, to) },
                        onDeletePlaylist = {
                            onDeletePlaylist(playlist.id)
                            onCloseDetail()
                        },
                        onOpenSongMore = onOpenSongMore,
                    )
                }
            }
            DetailRoute.None -> {
                when (page.tab) {
                    GlassTab.HOME -> HomeTabView(
                        songs = songs,
                        albums = albums,
                        playlists = playlists,
                        favoriteSongIds = favoriteSongIds,
                        coverOverrides = coverOverrides,
                        titleOverrides = titleOverrides,
                        artistOverrides = artistOverrides,
                        isRealLibrary = isRealLibrary,
                        hasAudioPermission = hasAudioPermission,
                        onGrantAudioPermission = onGrantAudioPermission,
                        onRescanLibrary = onRescanLibrary,
                        loadedSongId = loadedSongId,
                        isPlaying = isPlaying,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onPlaySong = onPlaySong,
                        onShuffleSongs = onShuffleSongs,
                        onOpenAlbum = { onOpenDetail(DetailRoute.AlbumDetail(it.id)) },
                        onOpenPlaylist = { onOpenDetail(DetailRoute.PlaylistDetail(it.id)) },
                        onToggleFavorite = onToggleFavorite,
                        onOpenSongMore = onOpenSongMore,
                    )
                    GlassTab.ARTISTS -> ArtistsTabView(
                        artists = artists,
                        songs = songs,
                        albums = albums,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onOpenArtist = { onOpenDetail(DetailRoute.ArtistDetail(it.id)) },
                    )
                    GlassTab.ALBUMS -> AlbumsTabView(
                        albums = albums,
                        songs = songs,
                        coverOverrides = coverOverrides,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onOpenAlbum = { onOpenDetail(DetailRoute.AlbumDetail(it.id)) },
                    )
                    GlassTab.SONGS -> SongsTabView(
                        songs = songs,
                        coverOverrides = coverOverrides,
                        titleOverrides = titleOverrides,
                        artistOverrides = artistOverrides,
                        isRealLibrary = isRealLibrary,
                        hasAudioPermission = hasAudioPermission,
                        onGrantAudioPermission = onGrantAudioPermission,
                        onRescanLibrary = onRescanLibrary,
                        favoriteSongIds = favoriteSongIds,
                        loadedSongId = loadedSongId,
                        isPlaying = isPlaying,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onPlaySong = onPlaySong,
                        onShuffleSongs = onShuffleSongs,
                        onToggleFavorite = onToggleFavorite,
                        onOpenSongMore = onOpenSongMore,
                    )
                    GlassTab.PLAYLISTS -> PlaylistsTabView(
                        playlists = playlists,
                        allSongs = songs,
                        coverOverrides = coverOverrides,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onCreatePlaylist = onCreatePlaylist,
                        onOpenPlaylist = { onOpenDetail(DetailRoute.PlaylistDetail(it.id)) },
                    )
                    GlassTab.FAVORITES -> FavoritesTabView(
                        songs = songs,
                        favoriteSongIds = favoriteSongIds,
                        coverOverrides = coverOverrides,
                        titleOverrides = titleOverrides,
                        artistOverrides = artistOverrides,
                        loadedSongId = loadedSongId,
                        isPlaying = isPlaying,
                        bottomInsetDp = bottomInsetDp,
                        tokens = tokens,
                        onPlaySong = onPlaySong,
                        onShuffleSongs = onShuffleSongs,
                        onToggleFavorite = onToggleFavorite,
                        onOpenSongMore = onOpenSongMore,
                    )
                    }
                }
            }
        }
        }
    }
}
}

@Composable
private fun TabPageHeader(
    title: String,
    subtitle: String,
    tokens: AppColorTokens,
    onBack: (() -> Unit)? = null,
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val surface = Color(tokens.surfaceArgb)
    val divider = Color(tokens.dividerArgb)

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            // Top-right 132dp reservation prevents collision with persistent Search & Menu buttons
            .padding(
                start = DesignTokens.SPACE_MD_DP.dp,
                end = 132.dp,
                top = DesignTokens.SPACE_SM_DP.dp,
                bottom = DesignTokens.SPACE_SM_MD_DP.dp,
            ),
    ) {
        if (onBack != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                    .clip(CircleShape)
                    .background(surface)
                    .border(1.dp, divider, CircleShape)
                    .semantics {
                        role = Role.Button
                        contentDescription = "Back"
                    }
                    .clickable(onClick = onBack),
            ) {
                Image(
                    imageVector = AppIcons.ChevronLeft,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(
                        strictIconInk(LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false),
                    ),
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_MD_DP.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            BasicText(
                text = title,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = font,
                    color = textPrimary,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                ),
            )
            Spacer(modifier = Modifier.height(2.dp))
            BasicText(
                text = subtitle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = TextStyle(
                    fontFamily = font,
                    color = textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                ),
            )
        }
    }
}

@Composable
private fun HomeTabView(
    songs: List<Song>,
    albums: List<Album>,
    playlists: List<UserPlaylist>,
    favoriteSongIds: Set<Int>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String>,
    artistOverrides: Map<Int, String>,
    isRealLibrary: Boolean,
    hasAudioPermission: Boolean,
    onGrantAudioPermission: () -> Unit,
    onRescanLibrary: () -> Unit,
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onPlaySong: (Song, List<Song>) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onOpenPlaylist: (UserPlaylist) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenSongMore: (Song) -> Unit,
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val surface = Color(tokens.surfaceArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)

    val featuredSongs = remember(songs, coverOverrides) {
        val withArt = songs.filter { CoverLoader.resolvedCoverSource(it, coverOverrides).hasArt }
        val others = songs.filter { !CoverLoader.resolvedCoverSource(it, coverOverrides).hasArt }.take(5)
        (withArt + others).take(16)
    }
    val favSongs = remember(songs, favoriteSongIds) { songs.filter { it.id in favoriteSongIds } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "home_header") {
            TabPageHeader(
                title = "Home",
                subtitle = if (isRealLibrary) {
                    "${songs.size} local tracks • ${albums.size} albums"
                } else {
                    "Fallback demo • ${songs.size} tracks"
                },
                tokens = tokens,
            )
        }

        if (!isRealLibrary) {
            item(key = "home_local_status") {
                LocalLibraryStatusBanner(
                    hasAudioPermission = hasAudioPermission,
                    tokens = tokens,
                    onGrantPermission = onGrantAudioPermission,
                    onRescan = onRescanLibrary,
                )
            }
        }

        item(key = "home_quick_actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                PrimaryActionPill(
                    label = "Shuffle Library",
                    container = accent,
                    contentColor = onAccent,
                    onClick = { onShuffleSongs(songs) },
                )
                if (favSongs.isNotEmpty()) {
                    PrimaryActionPill(
                        label = "Play Favorites (${favSongs.size})",
                        container = surface,
                        contentColor = textPrimary,
                        onClick = { onPlaySong(favSongs.first(), favSongs) },
                    )
                }
            }
        }

        item(key = "home_spotlight_title") {
            SectionTitle("Top Picks", tokens)
        }

        item(key = "home_spotlight_row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = DesignTokens.SPACE_MD_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_MD_DP.dp),
            ) {
                items(featuredSongs, key = { it.id }) { song ->
                    val covSrc = CoverLoader.resolvedCoverSource(song, coverOverrides)
                    Column(
                        modifier = Modifier
                            .width(136.dp)
                            .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                            .background(surface)
                            .clickable { onPlaySong(song, songs) }
                            .padding(DesignTokens.SPACE_SM_DP.dp),
                    ) {
                        SongArtworkBox(
                            songId = song.id,
                            coverIndex = covSrc.coverIndex,
                            coverSource = covSrc,
                            size = 120.dp,
                            cornerRadius = DesignTokens.RADIUS_SM_DP.dp,
                        )
                        Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
                        BasicText(
                            text = CoverLoader.resolvedTitle(song, titleOverrides),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        BasicText(
                            text = CoverLoader.resolvedArtist(song, artistOverrides),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = textSecondary,
                                fontSize = 12.sp,
                            ),
                        )
                    }
                }
            }
        }

        item(key = "home_albums_title") {
            SectionTitle("Albums", tokens)
        }

        item(key = "home_albums_row") {
            LazyRow(
                contentPadding = PaddingValues(horizontal = DesignTokens.SPACE_MD_DP.dp),
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_MD_DP.dp),
            ) {
                items(albums, key = { it.id }) { album ->
                    val resolvedCoverSrc = CoverLoader.resolvedAlbumCoverSource(album, songs, coverOverrides)
                    Column(
                        modifier = Modifier
                            .width(124.dp)
                            .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                            .clickable { onOpenAlbum(album) },
                    ) {
                        SongArtworkBox(
                            songId = album.id + 100,
                            coverIndex = resolvedCoverSrc.coverIndex,
                            coverSource = resolvedCoverSrc,
                            size = 124.dp,
                            cornerRadius = DesignTokens.RADIUS_MD_DP.dp,
                        )
                        Spacer(modifier = Modifier.height(DesignTokens.SPACE_XS_DP.dp))
                        BasicText(
                            text = album.title,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                        )
                        BasicText(
                            text = album.artist,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = textSecondary,
                                fontSize = 12.sp,
                            ),
                        )
                    }
                }
            }
        }

        if (playlists.isNotEmpty()) {
            item(key = "home_playlists_title") {
                SectionTitle("Playlists", tokens)
            }
            item(key = "home_playlists_strip") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = DesignTokens.SPACE_MD_DP.dp),
                ) {
                    playlists.forEach { pl ->
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier
                                .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                                .background(surface)
                                .clickable { onOpenPlaylist(pl) }
                                .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
                        ) {
                            BasicText(
                                text = "${pl.name} • ${pl.songIds.size}",
                                style = TextStyle(
                                    fontFamily = font,
                                    color = textPrimary,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Medium,
                                ),
                            )
                        }
                    }
                }
            }
        }

        item(key = "home_recent_title") {
            SectionTitle("Library Highlights", tokens)
        }

        items(songs.take(10), key = { "home_song_${it.id}" }) { song ->
            OpaqueSongRow(
                song = song,
                coverIndex = CoverLoader.resolvedCoverIndex(song, coverOverrides),
                coverSource = CoverLoader.resolvedCoverSource(song, coverOverrides),
                titleText = CoverLoader.resolvedTitle(song, titleOverrides),
                artistText = CoverLoader.resolvedArtist(song, artistOverrides),
                isCurrent = loadedSongId == song.id,
                isPlaying = isPlaying && loadedSongId == song.id,
                isFavorite = song.id in favoriteSongIds,
                tokens = tokens,
                onClick = { onPlaySong(song, songs) },
                onToggleFavorite = { onToggleFavorite(song.id) },
                onMoreClick = { onOpenSongMore(song) },
            )
        }
    }
}

@Composable
private fun SongsTabView(
    songs: List<Song>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String>,
    artistOverrides: Map<Int, String>,
    isRealLibrary: Boolean,
    hasAudioPermission: Boolean,
    onGrantAudioPermission: () -> Unit,
    onRescanLibrary: () -> Unit,
    favoriteSongIds: Set<Int>,
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onPlaySong: (Song, List<Song>) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenSongMore: (Song) -> Unit,
) {
    var sortOrder by remember { mutableStateOf(SongSortOrder.DEFAULT) }
    val sorted = remember(songs, sortOrder, coverOverrides, titleOverrides, artistOverrides) {
        when (sortOrder) {
            SongSortOrder.DEFAULT -> songs
            SongSortOrder.TITLE -> songs.sortedBy { CoverLoader.resolvedTitle(it, titleOverrides).lowercase() }
            SongSortOrder.ARTIST -> songs.sortedBy { CoverLoader.resolvedArtist(it, artistOverrides).lowercase() }
            SongSortOrder.ARTWORK -> songs.sortedByDescending {
                CoverLoader.resolvedCoverSource(it, coverOverrides).hasArt
            }
        }
    }

    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),

        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "songs_header") {
            TabPageHeader(
                title = "Songs",
                subtitle = if (isRealLibrary) {
                    "${sorted.size} local tracks"
                } else {
                    "Fallback demo • ${sorted.size} tracks"
                },
                tokens = tokens,
            )
        }

        if (!isRealLibrary) {
            item(key = "songs_local_status") {
                LocalLibraryStatusBanner(
                    hasAudioPermission = hasAudioPermission,
                    tokens = tokens,
                    onGrantPermission = onGrantAudioPermission,
                    onRescan = onRescanLibrary,
                )
            }
        }

        item(key = "songs_controls") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                PrimaryActionPill(
                    label = "Shuffle All",
                    container = accent,
                    contentColor = onAccent,
                    onClick = { onShuffleSongs(sorted) },
                )
                SongSortOrder.entries.forEach { order ->
                    val sel = sortOrder == order
                    PrimaryActionPill(
                        label = order.label,
                        container = if (sel) textPrimary else surface,
                        contentColor = if (sel) Color(tokens.backgroundArgb) else textPrimary,
                        onClick = { sortOrder = order },
                    )
                }
            }
        }

        items(sorted, key = { it.id }) { song ->
            OpaqueSongRow(
                song = song,
                coverIndex = CoverLoader.resolvedCoverIndex(song, coverOverrides),
                coverSource = CoverLoader.resolvedCoverSource(song, coverOverrides),
                titleText = CoverLoader.resolvedTitle(song, titleOverrides),
                artistText = CoverLoader.resolvedArtist(song, artistOverrides),
                isCurrent = loadedSongId == song.id,
                isPlaying = isPlaying && loadedSongId == song.id,
                isFavorite = song.id in favoriteSongIds,
                tokens = tokens,
                onClick = { onPlaySong(song, sorted) },
                onToggleFavorite = { onToggleFavorite(song.id) },
                onMoreClick = { onOpenSongMore(song) },
            )
        }
    }
}

@Composable
private fun AlbumsTabView(
    albums: List<Album>,
    songs: List<Song>,
    coverOverrides: Map<Int, Int>,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onOpenAlbum: (Album) -> Unit,
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val surface = Color(tokens.surfaceArgb)

    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = DesignTokens.SPACE_MD_DP.dp,
            end = DesignTokens.SPACE_MD_DP.dp,
            bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_MD_DP.dp),
        verticalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_MD_DP.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "albums_header") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(end = 116.dp, top = DesignTokens.SPACE_SM_DP.dp, bottom = DesignTokens.SPACE_XS_DP.dp),
            ) {
                BasicText(
                    text = "Albums",
                    style = TextStyle(
                        fontFamily = font,
                        color = textPrimary,
                        fontSize = 30.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                BasicText(
                    text = "${albums.size} albums",
                    style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 14.sp),
                )
            }
        }

        items(albums, key = { it.id }) { album ->
            val covSrc = CoverLoader.resolvedAlbumCoverSource(album, songs, coverOverrides)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                    .background(surface)
                    .clickable { onOpenAlbum(album) }
                    .padding(DesignTokens.SPACE_SM_DP.dp),
            ) {
                SongArtworkBox(
                    songId = album.id + 100,
                    coverIndex = covSrc.coverIndex,
                    coverSource = covSrc,
                    size = null,
                    cornerRadius = DesignTokens.RADIUS_SM_DP.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f),
                )
                Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_DP.dp))
                BasicText(
                    text = album.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = textPrimary,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    ),
                )
                BasicText(
                    text = "${album.artist} • ${album.songIds.size} tracks",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                )
            }
        }
    }
}

@Composable
private fun ArtistsTabView(
    artists: List<Artist>,
    songs: List<Song>,
    albums: List<Album>,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onOpenArtist: (Artist) -> Unit,
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val divider = Color(tokens.dividerArgb)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "artists_header") {
            TabPageHeader(
                title = "Artists",
                subtitle = "${artists.size} artists",
                tokens = tokens,
            )
        }

        items(artists, key = { it.id }) { artist ->
            val trackCount = remember(artist.name, songs) { songs.count { it.artist == artist.name } }
            val albumCount = remember(artist.name, albums) { albums.count { it.artist == artist.name } }
            val portraitSrc = remember(artist.coverIndex, artist.albumArtUri) {
                CoverLoader.CoverSource(coverIndex = artist.coverIndex, artUri = artist.albumArtUri)
            }
            val portrait = CoverLoader.rememberCoverBitmap(portraitSrc, 160)
            val grad = remember(artist.id) { CoverLoader.coverlessGradient(artist.id) }

            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .defaultMinSize(minHeight = 68.dp)
                        .clickable { onOpenArtist(artist) }
                        .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
                ) {
                    val artistTuning = LocalGradientTuning.current.artistPlaceholder
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape),
                    ) {
                        if (portrait != null) {
                            Image(
                                bitmap = portrait,
                                contentDescription = artist.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize(),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        TunedLinearBrush(
                                            colors = listOf(
                                                Color(artistTuning.startColorOverride?.toInt() ?: grad.first.toArgb()),
                                                Color(artistTuning.middleColorArgb.toInt()).copy(alpha = artistTuning.middleAlpha),
                                                Color(artistTuning.endColorOverride?.toInt() ?: grad.second.toArgb()),
                                            ),
                                            stops = listOf(artistTuning.startPosition, artistTuning.middlePosition, artistTuning.endPosition),
                                            startX = artistTuning.startX, startY = artistTuning.startY,
                                            endX = artistTuning.endX, endY = artistTuning.endY,
                                        ),
                                    ),
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_MD_DP.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        BasicText(
                            text = artist.name,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(
                                fontFamily = font,
                                color = textPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                            ),
                        )
                        BasicText(
                            text = "$trackCount tracks" + if (albumCount > 0) " • $albumCount albums" else "",
                            style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                        )
                    }
                    Image(
                        imageVector = AppIcons.ChevronRight,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(
                            strictIconInk(LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false),
                        ),
                        modifier = Modifier.size(18.dp),
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 80.dp, end = DesignTokens.SPACE_MD_DP.dp)
                        .height(1.dp)
                        .background(divider.copy(alpha = 0.45f)),
                )
            }
        }
    }
}

@Composable
private fun PlaylistsTabView(
    playlists: List<UserPlaylist>,
    allSongs: List<Song>,
    coverOverrides: Map<Int, Int>,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onCreatePlaylist: (String) -> Unit,
    onOpenPlaylist: (UserPlaylist) -> Unit,
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val surface = Color(tokens.surfaceArgb)
    val divider = Color(tokens.dividerArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)

    val nameState = rememberTextFieldState()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "playlists_header") {
            TabPageHeader(
                title = "Playlists",
                subtitle = "${playlists.size} playlists",
                tokens = tokens,
            )
        }

        item(key = "playlists_creator") {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                        .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                        .background(surface)
                        .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    BasicTextField(
                        state = nameState,
                        lineLimits = TextFieldLineLimits.SingleLine,
                        textStyle = TextStyle(fontFamily = font, color = textPrimary, fontSize = 14.sp),
                        cursorBrush = SolidColor(accent),
                        decorator = TextFieldDecorator { inner ->
                            Box {
                                if (nameState.text.isEmpty()) {
                                    BasicText(
                                        text = "New playlist name...",
                                        style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 14.sp),
                                    )
                                }
                                inner()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_DP.dp))
                PrimaryActionPill(
                    label = "+ Create",
                    container = accent,
                    contentColor = onAccent,
                    onClick = {
                        val candidate = nameState.text.toString().trim()
                        if (candidate.isNotEmpty()) {
                            onCreatePlaylist(candidate)
                            nameState.clearText()
                        }
                    },
                )
            }
        }

        items(playlists, key = { it.id }) { playlist ->
            val firstSong = playlist.songIds.firstOrNull()?.let { id -> allSongs.firstOrNull { it.id == id } }
            val covSrc = firstSong?.let { CoverLoader.resolvedCoverSource(it, coverOverrides) }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 68.dp)
                    .clickable { onOpenPlaylist(playlist) }
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                SongArtworkBox(
                    songId = playlist.id.hashCode().and(0xFF),
                    coverIndex = covSrc?.coverIndex,
                    coverSource = covSrc,
                    size = 52.dp,
                    cornerRadius = DesignTokens.RADIUS_SM_DP.dp,
                )
                Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_MD_DP.dp))
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = playlist.name,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = font,
                            color = textPrimary,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                        ),
                    )
                    BasicText(
                        text = "${playlist.songIds.size} tracks",
                        style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                    )
                }
                Image(
                    imageVector = AppIcons.ChevronRight,
                    contentDescription = null,
                    colorFilter = ColorFilter.tint(
                        strictIconInk(LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false),
                    ),
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun FavoritesTabView(
    songs: List<Song>,
    favoriteSongIds: Set<Int>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String>,
    artistOverrides: Map<Int, String>,
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onPlaySong: (Song, List<Song>) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenSongMore: (Song) -> Unit,
) {
    val font = LocalAppFontFamily.current
    val favSongs = remember(songs, favoriteSongIds) { songs.filter { it.id in favoriteSongIds } }
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "favorites_header") {
            TabPageHeader(
                title = "Favorites",
                subtitle = "${favSongs.size} saved tracks",
                tokens = tokens,
            )
        }

        if (favSongs.isNotEmpty()) {
            item(key = "favorites_actions") {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
                ) {
                    PrimaryActionPill(
                        label = "Play All",
                        container = accent,
                        contentColor = onAccent,
                        onClick = { onPlaySong(favSongs.first(), favSongs) },
                    )
                    PrimaryActionPill(
                        label = "Shuffle",
                        container = surface,
                        contentColor = textPrimary,
                        onClick = { onShuffleSongs(favSongs) },
                    )
                }
            }
            items(favSongs, key = { it.id }) { song ->
                OpaqueSongRow(
                    song = song,
                    coverIndex = CoverLoader.resolvedCoverIndex(song, coverOverrides),
                    coverSource = CoverLoader.resolvedCoverSource(song, coverOverrides),
                    titleText = CoverLoader.resolvedTitle(song, titleOverrides),
                    artistText = CoverLoader.resolvedArtist(song, artistOverrides),
                    isCurrent = loadedSongId == song.id,
                    isPlaying = isPlaying && loadedSongId == song.id,
                    isFavorite = true,
                    tokens = tokens,
                    onClick = { onPlaySong(song, favSongs) },
                    onToggleFavorite = { onToggleFavorite(song.id) },
                    onMoreClick = { onOpenSongMore(song) },
                )
            }
        } else {
            item(key = "favorites_empty") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(DesignTokens.SPACE_LG_DP.dp)
                        .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                        .background(surface)
                        .padding(DesignTokens.SPACE_LG_DP.dp),
                ) {
                    BasicText(
                        text = "No favorite songs yet. Tap the heart icon on any song or in Now Playing to save it here.",
                        style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 14.sp),
                    )
                }
            }
        }
    }
}

@Composable
private fun AlbumDetailView(
    album: Album,
    allSongs: List<Song>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String>,
    artistOverrides: Map<Int, String>,
    favoriteSongIds: Set<Int>,
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onBack: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenSongMore: (Song) -> Unit,
) {
    val albumSongs = remember(album, allSongs) {
        album.songIds.mapNotNull { id -> allSongs.firstOrNull { it.id == id } }
    }
    val resolvedCovSrc = CoverLoader.resolvedAlbumCoverSource(album, allSongs, coverOverrides)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "album_detail_header") {
            TabPageHeader(
                title = album.title,
                subtitle = "${album.artist} • ${albumSongs.size} tracks",
                tokens = tokens,
                onBack = onBack,
            )
        }
        item(key = "album_detail_hero") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                SongArtworkBox(
                    songId = album.id + 100,
                    coverIndex = resolvedCovSrc.coverIndex,
                    coverSource = resolvedCovSrc,
                    size = 196.dp,
                    cornerRadius = DesignTokens.RADIUS_LG_DP.dp,
                )
                Spacer(modifier = Modifier.height(DesignTokens.SPACE_MD_DP.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp)) {
                    PrimaryActionPill(
                        label = "Play Album",
                        container = accent,
                        contentColor = onAccent,
                        onClick = { if (albumSongs.isNotEmpty()) onPlaySong(albumSongs.first(), albumSongs) },
                    )
                    PrimaryActionPill(
                        label = "Shuffle",
                        container = surface,
                        contentColor = textPrimary,
                        onClick = { onShuffleSongs(albumSongs) },
                    )
                }
            }
        }
        items(albumSongs, key = { it.id }) { song ->
            OpaqueSongRow(
                song = song,
                coverIndex = CoverLoader.resolvedCoverIndex(song, coverOverrides),
                coverSource = CoverLoader.resolvedCoverSource(song, coverOverrides),
                titleText = CoverLoader.resolvedTitle(song, titleOverrides),
                artistText = CoverLoader.resolvedArtist(song, artistOverrides),
                isCurrent = loadedSongId == song.id,
                isPlaying = isPlaying && loadedSongId == song.id,
                isFavorite = song.id in favoriteSongIds,
                tokens = tokens,
                onClick = { onPlaySong(song, albumSongs) },
                onToggleFavorite = { onToggleFavorite(song.id) },
                onMoreClick = { onOpenSongMore(song) },
            )
        }
    }
}

@Composable
private fun ArtistDetailView(
    artist: Artist,
    allSongs: List<Song>,
    allAlbums: List<Album>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String>,
    artistOverrides: Map<Int, String>,
    favoriteSongIds: Set<Int>,
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onBack: () -> Unit,
    onOpenAlbum: (Album) -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onToggleFavorite: (Int) -> Unit,
    onOpenSongMore: (Song) -> Unit,
) {
    val artistSongs = remember(artist.name, allSongs) { allSongs.filter { it.artist == artist.name } }
    val artistAlbums = remember(artist.name, allAlbums) { allAlbums.filter { it.artist == artist.name } }
    val font = LocalAppFontFamily.current
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "artist_header") {
            TabPageHeader(
                title = artist.name,
                subtitle = "${artistSongs.size} tracks",
                tokens = tokens,
                onBack = onBack,
            )
        }
        item(key = "artist_actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier.padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                PrimaryActionPill(
                    label = "Play All",
                    container = accent,
                    contentColor = onAccent,
                    onClick = { if (artistSongs.isNotEmpty()) onPlaySong(artistSongs.first(), artistSongs) },
                )
                PrimaryActionPill(
                    label = "Shuffle",
                    container = surface,
                    contentColor = textPrimary,
                    onClick = { onShuffleSongs(artistSongs) },
                )
            }
        }
        if (artistAlbums.isNotEmpty()) {
            item(key = "artist_albums") {
                SectionTitle("Albums", tokens)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = DesignTokens.SPACE_MD_DP.dp),
                ) {
                    artistAlbums.forEach { album ->
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
                                .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
                                .background(surface)
                                .clickable { onOpenAlbum(album) }
                                .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 12.dp),
                        ) {
                            BasicText(
                                text = album.title,
                                style = TextStyle(fontFamily = font, color = textPrimary, fontSize = 14.sp),
                            )
                        }
                    }
                }
            }
        }
        item(key = "artist_songs_title") {
            SectionTitle("Songs", tokens)
        }
        items(artistSongs, key = { it.id }) { song ->
            OpaqueSongRow(
                song = song,
                coverIndex = CoverLoader.resolvedCoverIndex(song, coverOverrides),
                coverSource = CoverLoader.resolvedCoverSource(song, coverOverrides),
                titleText = CoverLoader.resolvedTitle(song, titleOverrides),
                artistText = CoverLoader.resolvedArtist(song, artistOverrides),
                isCurrent = loadedSongId == song.id,
                isPlaying = isPlaying && loadedSongId == song.id,
                isFavorite = song.id in favoriteSongIds,
                tokens = tokens,
                onClick = { onPlaySong(song, artistSongs) },
                onToggleFavorite = { onToggleFavorite(song.id) },
                onMoreClick = { onOpenSongMore(song) },
            )
        }
    }
}

@Composable
private fun PlaylistDetailView(
    playlist: UserPlaylist,
    allSongs: List<Song>,
    coverOverrides: Map<Int, Int>,
    titleOverrides: Map<Int, String> = emptyMap(),
    artistOverrides: Map<Int, String> = emptyMap(),
    loadedSongId: Int?,
    isPlaying: Boolean,
    bottomInsetDp: Float,
    tokens: AppColorTokens,
    onBack: () -> Unit,
    onPlaySong: (Song, List<Song>) -> Unit,
    onShuffleSongs: (List<Song>) -> Unit,
    onAddTracks: () -> Unit,
    onRemoveAt: (Int) -> Unit,
    onMove: (Int, Int) -> Unit,
    onDeletePlaylist: () -> Unit,
    onOpenSongMore: (Song) -> Unit,
) {
    val playlistSongs = remember(playlist.songIds, allSongs) {
        playlist.songIds.mapNotNull { id -> allSongs.firstOrNull { it.id == id } }
    }
    val font = LocalAppFontFamily.current
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val destructive = Color(tokens.destructiveArgb)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = (bottomInsetDp + DesignTokens.SPACE_MD_DP).dp),
    ) {
        item(key = "pl_header") {
            TabPageHeader(
                title = playlist.name,
                subtitle = "${playlistSongs.size} tracks",
                tokens = tokens,
                onBack = onBack,
            )
        }
        item(key = "pl_actions") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(DesignTokens.SPACE_SM_DP.dp),
                modifier = Modifier
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp),
            ) {
                PrimaryActionPill(
                    label = "Play",
                    container = accent,
                    contentColor = onAccent,
                    onClick = { if (playlistSongs.isNotEmpty()) onPlaySong(playlistSongs.first(), playlistSongs) },
                )
                PrimaryActionPill(
                    label = "Shuffle",
                    container = surface,
                    contentColor = textPrimary,
                    onClick = { onShuffleSongs(playlistSongs) },
                )
                PrimaryActionPill(
                    label = "+ Add Songs",
                    container = surface,
                    contentColor = textPrimary,
                    onClick = onAddTracks,
                )
                PrimaryActionPill(
                    label = "Delete",
                    container = surface,
                    contentColor = destructive,
                    onClick = onDeletePlaylist,
                )
            }
        }
        itemsIndexed(playlistSongs, key = { idx, s -> "${idx}_${s.id}" }) { idx, song ->
            val isCurrent = loadedSongId == song.id
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 64.dp)
                    .clickable { onPlaySong(song, playlistSongs) }
                    .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 6.dp),
            ) {
                val covSrc = CoverLoader.resolvedCoverSource(song, coverOverrides)
                SongArtworkBox(
                    songId = song.id,
                    coverIndex = covSrc.coverIndex,
                    coverSource = covSrc,
                    size = 48.dp,
                    cornerRadius = DesignTokens.RADIUS_SM_DP.dp,
                )
                Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_MD_DP.dp))
                Column(modifier = Modifier.weight(1f)) {
                    BasicText(
                        text = CoverLoader.resolvedTitle(song, titleOverrides),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(
                            fontFamily = font,
                            color = if (isCurrent) accent else textPrimary,
                            fontSize = 16.sp,
                            fontWeight = if (isCurrent && isPlaying) FontWeight.Bold else FontWeight.SemiBold,
                        ),
                    )
                    BasicText(
                        text = "${CoverLoader.resolvedArtist(song, artistOverrides)} • ${song.duration}",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = TextStyle(fontFamily = font, color = textSecondary, fontSize = 12.sp),
                    )
                }
                val iconInk = strictIconInk(LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false)
                if (idx > 0) {
                    SmallIconButton(
                        icon = AppIcons.ChevronLeft,
                        contentDescription = "Move up",
                        tint = iconInk,
                        onClick = { onMove(idx, idx - 1) },
                    )
                }
                SmallIconButton(
                    icon = AppIcons.Close,
                    contentDescription = "Remove from playlist",
                    tint = iconInk,
                    onClick = { onRemoveAt(idx) },
                )
                SmallIconButton(
                    icon = AppIcons.More,
                    contentDescription = "More options",
                    tint = iconInk,
                    onClick = { onOpenSongMore(song) },
                )
            }
        }
    }
}

@Composable
fun OpaqueSongRow(
    song: Song,
    coverIndex: Int?,
    isCurrent: Boolean,
    isPlaying: Boolean,
    isFavorite: Boolean,
    tokens: AppColorTokens,
    onClick: () -> Unit,
    onToggleFavorite: () -> Unit,
    onMoreClick: () -> Unit,
    coverSource: CoverLoader.CoverSource? = null,
    titleText: String = song.title,
    artistText: String = song.artist,
) {
    val font = LocalAppFontFamily.current
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val accent = Color(tokens.accentArgb)
    val divider = Color(tokens.dividerArgb)

    Column {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 64.dp)
                .clickable(onClick = onClick)
                .padding(start = DesignTokens.SPACE_MD_DP.dp, end = DesignTokens.SPACE_SM_DP.dp, top = 6.dp, bottom = 6.dp),
        ) {
            SongArtworkBox(
                songId = song.id,
                coverIndex = coverIndex,
                coverSource = coverSource,
                size = 48.dp,
                cornerRadius = DesignTokens.RADIUS_SM_DP.dp,
            )
            Spacer(modifier = Modifier.width(DesignTokens.SPACE_SM_MD_DP.dp))
            Column(modifier = Modifier.weight(1f)) {
                BasicText(
                    text = titleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = if (isCurrent) accent else textPrimary,
                        fontSize = 16.sp,
                        fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    ),
                )
                Spacer(modifier = Modifier.height(2.dp))
                BasicText(
                    text = "$artistText • ${song.album}",
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = TextStyle(
                        fontFamily = font,
                        color = textSecondary,
                        fontSize = 12.sp,
                    ),
                )
            }
            BasicText(
                text = if (isCurrent && isPlaying) "▶ ${song.duration}" else song.duration,
                style = TextStyle(
                    fontFamily = font,
                    color = if (isCurrent) accent else textSecondary,
                    fontSize = 12.sp,
                ),
            )
            val iconInk = strictIconInk(LocalGlassThemeEnv.current?.appearanceSnapshot?.isDark ?: false)
            SmallIconButton(
                icon = if (isFavorite) AppIcons.Heart else AppIcons.HeartOutline,
                contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                tint = iconInk.copy(alpha = if (isFavorite) 1f else 0.72f),
                onClick = onToggleFavorite,
            )
            SmallIconButton(
                icon = AppIcons.More,
                contentDescription = "Track options for $titleText",
                tint = iconInk,
                onClick = onMoreClick,
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 76.dp, end = DesignTokens.SPACE_MD_DP.dp)
                .height(1.dp)
                .background(divider.copy(alpha = 0.45f)),
        )
    }
}

@Composable
fun SongArtworkBox(
    songId: Int,
    coverIndex: Int?,
    size: Dp?,
    cornerRadius: Dp,
    modifier: Modifier = Modifier,
    coverSource: CoverLoader.CoverSource? = null,
) {
    val resolvedSrc = coverSource ?: CoverLoader.CoverSource(coverIndex = coverIndex)
    val coverBmp = CoverLoader.rememberCoverBitmap(resolvedSrc, 256)
    val grad = remember(songId) { CoverLoader.coverlessGradient(songId) }
    val placeholderTuning = LocalGradientTuning.current.songAlbumPlaceholder
    val sizeMod = if (size != null) modifier.size(size) else modifier

    Box(
        modifier = sizeMod.clip(RoundedCornerShape(cornerRadius)),
    ) {
        if (coverBmp != null) {
            Image(
                bitmap = coverBmp,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            // Coverless thumbnails display a calm deterministic artwork gradient accented with subtle Halo warm glow
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        TunedLinearBrush(
                            colors = listOf(
                                Color(placeholderTuning.startColorOverride?.toInt() ?: grad.first.toArgb()),
                                Color(placeholderTuning.middleColorArgb.toInt()).copy(alpha = placeholderTuning.middleAlpha),
                                Color(placeholderTuning.endColorOverride?.toInt() ?: grad.second.toArgb()),
                            ),
                            stops = listOf(placeholderTuning.startPosition, placeholderTuning.middlePosition, placeholderTuning.endPosition),
                            startX = placeholderTuning.startX, startY = placeholderTuning.startY,
                            endX = placeholderTuning.endX, endY = placeholderTuning.endY,
                        ),
                    ),
            )
        }
    }
}

@Composable
private fun LocalLibraryStatusBanner(
    hasAudioPermission: Boolean,
    tokens: AppColorTokens,
    onGrantPermission: () -> Unit,
    onRescan: () -> Unit,
) {
    val font = LocalAppFontFamily.current
    val surface = Color(tokens.surfaceArgb)
    val textPrimary = Color(tokens.textPrimaryArgb)
    val textSecondary = Color(tokens.textSecondaryArgb)
    val divider = Color(tokens.dividerArgb)
    val accent = Color(tokens.accentArgb)
    val onAccent = Color(tokens.onAccentArgb)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = DesignTokens.SPACE_SM_DP.dp)
            .clip(RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
            .background(surface)
            .border(1.dp, divider, RoundedCornerShape(DesignTokens.RADIUS_MD_DP.dp))
            .padding(DesignTokens.SPACE_MD_DP.dp),
    ) {
        BasicText(
            text = if (hasAudioPermission) "No local tracks found on device" else "Local music permission denied",
            style = TextStyle(
                fontFamily = font,
                color = textPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
        Spacer(modifier = Modifier.height(4.dp))
        BasicText(
            text = if (hasAudioPermission) {
                "MediaStore scanned your device audio and found 0 tracks. Showing the clearly separated 50-track fallback demo library below."
            } else {
                "Grant local audio access so Spike Music can scan your phone's Music library. Showing the separated 50-track fallback demo library below."
            },
            style = TextStyle(
                fontFamily = font,
                color = textSecondary,
                fontSize = 13.sp,
            ),
        )
        Spacer(modifier = Modifier.height(DesignTokens.SPACE_SM_MD_DP.dp))
        PrimaryActionPill(
            label = if (hasAudioPermission) "Rescan Device Music" else "Grant Audio Permission",
            container = accent,
            contentColor = onAccent,
            onClick = if (hasAudioPermission) onRescan else onGrantPermission,
        )
    }
}

@Composable
private fun SectionTitle(title: String, tokens: AppColorTokens) {
    val font = LocalAppFontFamily.current
    BasicText(
        text = title,
        style = TextStyle(
            fontFamily = font,
            color = Color(tokens.textPrimaryArgb),
            fontSize = 20.sp,
            fontWeight = FontWeight.Bold,
        ),
        modifier = Modifier.padding(
            start = DesignTokens.SPACE_MD_DP.dp,
            end = DesignTokens.SPACE_MD_DP.dp,
            top = DesignTokens.SPACE_MD_DP.dp,
            bottom = DesignTokens.SPACE_SM_DP.dp,
        ),
    )
}

@Composable
fun PrimaryActionPill(
    label: String,
    container: Color,
    contentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val font = LocalAppFontFamily.current
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .defaultMinSize(minWidth = DesignTokens.MIN_TOUCH_TARGET_DP.dp, minHeight = DesignTokens.MIN_TOUCH_TARGET_DP.dp)
            .clip(RoundedCornerShape(DesignTokens.RADIUS_LG_DP.dp))
            .background(container)
            .semantics { role = Role.Button }
            .clickable(onClick = onClick)
            .padding(horizontal = DesignTokens.SPACE_MD_DP.dp, vertical = 10.dp),
    ) {
        BasicText(
            text = label,
            maxLines = 1,
            style = TextStyle(
                fontFamily = font,
                color = contentColor,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
            ),
        )
    }
}

@Composable
private fun SmallIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(DesignTokens.MIN_TOUCH_TARGET_DP.dp)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                this.contentDescription = contentDescription
            }
            .clickable(onClick = onClick),
    ) {
        Image(
            imageVector = icon,
            contentDescription = null,
            colorFilter = ColorFilter.tint(tint),
            modifier = Modifier.size(20.dp),
        )
    }
}
