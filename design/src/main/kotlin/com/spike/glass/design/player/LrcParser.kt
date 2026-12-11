package com.spike.glass.design.player

/**
 * Real-lyrics parsing/lookup helpers for the app's music lyrics folder (`§5` redo prompt /
 * `KNOWN-BUGS.md` §23 C). Pure Kotlin so JVM tests verify them without Android. Generated
 * lyrics are DELETED; a lyric exists only when a real `.lrc` file parses to timed lines.
 */
object LrcParser {

    data class TimedLine(val timeMs: Long, val text: String)

    /**
     * LRC parser: timed lines only (`[mm:ss.xx] text`; several timestamps per line allowed).
     * Metadata tags (`[ar:...]`, `[ti:...]`) and untimed text are ignored. Output sorted by time.
     */
    fun parseLrc(text: String): List<TimedLine> {
        val stamp = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")
        val out = ArrayList<TimedLine>()
        for (raw in text.lineSequence()) {
            val stamps = stamp.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val body = stamp.replace(raw, "").trim()
            if (body.isEmpty()) continue
            for (m in stamps) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = m.groupValues[3]
                val fracMs = when {
                    fracRaw.isEmpty() -> 0L
                    fracRaw.length == 1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    fracRaw.length == 2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                out += TimedLine(timeMs = min * 60_000L + sec * 1_000L + fracMs, text = body)
            }
        }
        return out.sortedBy { it.timeMs }
    }

    /** Deterministic `.lrc` lookup names for a track (id first, then title-based). Pure. */
    fun candidateLrcNames(id: Int, title: String, artist: String): List<String> {
        val names = LinkedHashSet<String>()
        names += "$id.lrc"
        val t = title.trim()
        val a = artist.trim()
        if (t.isNotEmpty()) {
            names += "$t.lrc"
            if (a.isNotEmpty()) names += "$t - $a.lrc"
        }
        return names.toList()
    }
}
