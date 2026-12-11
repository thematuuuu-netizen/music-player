package com.spike.glass.app.data

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.spike.glass.design.player.LrcParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

/**
 * REAL-lyrics catalog (`KNOWN-BUGS.md` §23 C / redo prompt §5). The generated/stanza lyrics are
 * deleted: a lyric exists ONLY when a real `.lrc` file for the track exists in the app's music
 * lyrics folder (the user places/uploads files there) — then it appears automatically. No lyric
 * = no text and no placeholder. This object stays the single lyrics mechanism; no second
 * subsystem is introduced.
 *
 * Lookup (deterministic, first hit wins): [candidateNames] inside each root attached via
 * [attachRoots] (`filesDir/lyrics`, `getExternalFilesDir("lyrics")`).
 */
object LyricsCatalog {

    private val roots = ArrayList<File>()
    private val cache = HashMap<Int, List<LyricLine>>()

    /** Registers the app's music lyrics folders. Called from `MainActivity.onCreate`. */
    fun attachRoots(dirs: List<File>) {
        roots.clear()
        for (dir in dirs) {
            if (dir.isDirectory || dir.mkdirs()) roots.add(dir)
        }
        cache.clear()
    }

    /** Deterministic `.lrc` lookup names for a track (id first, then title-based). Pure. */
    fun candidateNames(song: Song): List<String> =
        LrcParser.candidateLrcNames(song.id, song.title, song.artist)

    /**
     * LRC parser: timed lines only (`[mm:ss.xx] text`, several timestamps per line allowed).
     * Metadata tags (`[ar:...]`, `[ti:...]`) and untimed text are ignored. Pure logic lives in
     * [LrcParser] so JVM tests verify it directly.
     */
    fun parseLrc(text: String): List<LyricLine> =
        LrcParser.parseLrc(text).map { LyricLine(timeMs = it.timeMs, text = it.text) }

    /**
     * The catalog's existing entry point. Returns REAL lines only: cache-first, otherwise one
     * synchronous lookup pass over the attached roots. Empty list when no real lyric exists.
     */
    fun linesFor(song: Song): List<LyricLine> {
        cache[song.id]?.let { return it }
        val loaded = loadFromRoots(song)
        cache[song.id] = loaded
        return loaded
    }

    private fun loadFromRoots(song: Song): List<LyricLine> {
        if (roots.isEmpty()) return emptyList()
        val names = candidateNames(song)
        for (root in roots.toList()) {
            for (name in names) {
                val file = File(root, name)
                if (!file.isFile) continue
                val parsed = runCatching { parseLrc(file.readText()) }.getOrDefault(emptyList())
                if (parsed.isNotEmpty()) return parsed
            }
        }
        return emptyList()
    }

    fun activeLineIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var idx = 0
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs) idx = i else break
        }
        return idx
    }

    /**
     * Composition entry point: starts from the cache (no I/O in composition) and resolves any
     * missing real lyric on `Dispatchers.IO` exactly once per song.
     */
    @Composable
    fun rememberLinesFor(song: Song): List<LyricLine> {
        val cached = remember(song.id) { cache[song.id] ?: emptyList() }
        var lines by remember(song.id) { mutableStateOf(cached) }
        LaunchedEffect(song.id) {
            if (lines.isEmpty()) {
                val loaded = withContext(Dispatchers.IO) { linesFor(song) }
                if (loaded.isNotEmpty()) lines = loaded
            }
        }
        return lines
    }
}
