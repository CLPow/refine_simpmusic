package com.maxrave.simpmusic.lyrics

import com.maxrave.domain.data.model.metadata.Line
import com.maxrave.domain.lyrics.stripRichSyncTimestamps

class LyricTiming(
    val startMs: Long,
    val endMs: Long?,
    val isGap: Boolean,
)

fun lyricTimings(lines: List<Line>): List<LyricTiming> =
    lines.map { line ->
        val start = line.startTimeMs.toLongOrNull() ?: 0L
        LyricTiming(
            startMs = start,
            endMs = line.endTimeMs.toLongOrNull()?.takeIf { it > start },
            isGap = isLyricGap(line.words),
        )
    }

fun isLyricGap(words: String): Boolean = stripRichSyncTimestamps(words).all { it.isWhitespace() || it == '♪' || it == '♫' }

fun activeLyricIndex(
    timings: List<LyricTiming>,
    nowMs: Long,
): Int {
    if (nowMs <= 0) return -1
    val started = timings.indexOfLast { it.startMs <= nowMs }
    if (started < 0) return -1
    val line = timings[started]
    if (line.isGap) return -1
    val end = line.endMs
    return if (end != null && nowMs >= end) -1 else started
}

fun nextLyricIndex(
    timings: List<LyricTiming>,
    nowMs: Long,
): Int = timings.indexOfFirst { it.startMs > nowMs && !it.isGap }
