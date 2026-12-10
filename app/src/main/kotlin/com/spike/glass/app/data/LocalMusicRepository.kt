package com.spike.glass.app.data

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.spike.glass.design.player.PlaybackTimeFormat

enum class AudioPermissionState {
    NOT_REQUESTED,
    GRANTED,
    DENIED,
}

data class LocalLibrarySnapshot(
    val songs: List<Song>,
    val albums: List<Album>,
    val artists: List<Artist>,
    val isRealLibrary: Boolean,
)

/**
 * Queries real device music via `MediaStore.Audio.Media` (`§2`), manages scoped runtime permission
 * state, and provides a foreground-scoped `ContentObserver` (stopped automatically on `ON_STOP`).
 * Never hardcodes a folder path — MediaStore automatically indexes `/Music` and all audio stores.
 */
object LocalMusicRepository {

    fun requiredAudioPermission(): String =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    fun hasAudioPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, requiredAudioPermission()) ==
            PackageManager.PERMISSION_GRANTED

    fun scanDeviceMusic(context: Context): LocalLibrarySnapshot {
        if (!hasAudioPermission(context)) {
            return LocalLibrarySnapshot(
                songs = emptyList(),
                albums = emptyList(),
                artists = emptyList(),
                isRealLibrary = false,
            )
        }

        val resolver = context.applicationContext.contentResolver
        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.DATE_ADDED,
        )
        val selection = "(${MediaStore.Audio.Media.IS_MUSIC} != 0 OR " +
            "(${MediaStore.Audio.Media.IS_RINGTONE} = 0 AND " +
            "${MediaStore.Audio.Media.IS_NOTIFICATION} = 0 AND " +
            "${MediaStore.Audio.Media.IS_ALARM} = 0 AND " +
            "${MediaStore.Audio.Media.DURATION} >= 10000)) AND " +
            "${MediaStore.Audio.Media.DURATION} > 500"
        val sortOrder = "${MediaStore.Audio.Media.DATE_ADDED} DESC, ${MediaStore.Audio.Media.TITLE} ASC"

        val scannedSongs = mutableListOf<Song>()
        val usedIds = HashSet<Int>()

        runCatching {
            resolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                projection,
                selection,
                null,
                sortOrder,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
                val titleCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
                val artistCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
                val albumCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
                val albumIdCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
                val durCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
                val dateCol = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
                val albumArtBase = Uri.parse("content://media/external/audio/albumart")

                while (cursor.moveToNext()) {
                    val mediaId = cursor.getLong(idCol)
                    val title = cursor.getString(titleCol)?.takeIf { it.isNotBlank() } ?: "Untitled Track"
                    val rawArtist = cursor.getString(artistCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Unknown Artist"
                    val rawAlbum = cursor.getString(albumCol)?.takeIf {
                        it.isNotBlank() && it != "<unknown>"
                    } ?: "Single"
                    val albumId = cursor.getLong(albumIdCol)
                    val durMs = cursor.getLong(durCol).coerceAtLeast(1_000L)
                    val dateAdded = cursor.getLong(dateCol)

                    val contentUri = ContentUris.withAppendedId(
                        MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                        mediaId,
                    ).toString()
                    val artUri = if (albumId > 0L) {
                        ContentUris.withAppendedId(albumArtBase, albumId).toString()
                    } else {
                        null
                    }

                    // Offset real song IDs cleanly above synthetic 0..49
                    var appId = 100_000 + (mediaId.and(0x3FFF_FFFFL)).toInt()
                    while (!usedIds.add(appId)) {
                        appId++
                    }

                    scannedSongs += Song(
                        id = appId,
                        title = title,
                        artist = rawArtist,
                        album = rawAlbum,
                        duration = PlaybackTimeFormat.formatDurationMs(durMs),
                        coverIndex = null,
                        contentUri = contentUri,
                        albumArtUri = artUri,
                        mediaStoreAlbumId = albumId.takeIf { it > 0L },
                        dateAddedSec = dateAdded,
                        isLocal = true,
                        durationMs = durMs,
                    )
                }
            }
        }

        if (scannedSongs.isEmpty()) {
            return LocalLibrarySnapshot(
                songs = emptyList(),
                albums = emptyList(),
                artists = emptyList(),
                isRealLibrary = false,
            )
        }

        val albums = scannedSongs
            .groupBy { it.album to it.artist }
            .entries
            .mapIndexed { idx, (key, tracks) ->
                val leadArt = tracks.firstOrNull { it.albumArtUri != null }?.albumArtUri
                Album(
                    id = 100_000 + idx,
                    title = key.first,
                    artist = key.second,
                    coverIndex = null,
                    songIds = tracks.map { it.id },
                    albumArtUri = leadArt,
                )
            }
            .sortedBy { it.title.lowercase() }

        val artists = scannedSongs
            .groupBy { it.artist }
            .entries
            .mapIndexed { idx, (name, tracks) ->
                val leadArt = tracks.firstOrNull { it.albumArtUri != null }?.albumArtUri
                Artist(
                    id = 100_000 + idx,
                    name = name,
                    coverIndex = null,
                    albumArtUri = leadArt,
                )
            }
            .sortedBy { it.name.lowercase() }

        return LocalLibrarySnapshot(
            songs = scannedSongs,
            albums = albums,
            artists = artists,
            isRealLibrary = true,
        )
    }

    /**
     * Registers a debounced `MediaStore` observer cleanly returning an `unregister` handle so the
     * caller detaches it immediately on `ON_STOP` / disposal (`§4` battery guard).
     */
    fun registerObserver(
        context: Context,
        onChanged: () -> Unit,
    ): () -> Unit {
        val appCtx = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        val debouncedNotify = Runnable { onChanged() }
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                handler.removeCallbacks(debouncedNotify)
                handler.postDelayed(debouncedNotify, 350L)
            }
        }
        val registered = runCatching {
            appCtx.contentResolver.registerContentObserver(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                true,
                observer,
            )
            true
        }.getOrDefault(false)

        return {
            handler.removeCallbacks(debouncedNotify)
            if (registered) {
                runCatching { appCtx.contentResolver.unregisterContentObserver(observer) }
            }
        }
    }
}
