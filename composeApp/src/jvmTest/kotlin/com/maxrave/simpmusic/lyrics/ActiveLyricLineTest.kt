package com.maxrave.simpmusic.lyrics

import com.maxrave.domain.data.model.metadata.Line
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ActiveLyricLineTest {
    private fun line(
        start: Long,
        end: Long,
        words: String,
    ) = Line(endTimeMs = end.toString(), startTimeMs = start.toString(), words = words)

    private val timings =
        lyricTimings(
            listOf(
                line(1_000, 4_000, "First line"),
                line(4_000, 8_000, "Second line"),
                line(8_000, 12_000, "♪"),
                line(15_000, 18_000, "After the break"),
                line(18_000, 0, "No end time"),
            ),
        )

    @Test
    fun nothingIsActiveBeforeTheFirstLine() {
        assertEquals(-1, activeLyricIndex(timings, 0))
        assertEquals(-1, activeLyricIndex(timings, 500))
    }

    @Test
    fun theStartedLineIsActiveUntilItsEnd() {
        assertEquals(0, activeLyricIndex(timings, 1_000))
        assertEquals(0, activeLyricIndex(timings, 3_999))
        assertEquals(1, activeLyricIndex(timings, 4_000))
        assertEquals(3, activeLyricIndex(timings, 17_999))
    }

    @Test
    fun musicNoteAndEmptyLinesAreGaps() {
        assertEquals(-1, activeLyricIndex(timings, 9_000))
        assertTrue(isLyricGap(" ♪ "))
        assertTrue(isLyricGap(""))
        assertFalse(isLyricGap("♪ Hello"))
    }

    @Test
    fun noLineIsActiveAfterItsEndBeforeTheNextStarts() {
        assertEquals(-1, activeLyricIndex(timings, 13_000))
        assertEquals(3, activeLyricIndex(timings, 15_000))
    }

    @Test
    fun aLineWithoutAnEndTimeStaysActive() {
        assertEquals(4, activeLyricIndex(timings, 60_000))
    }

    @Test
    fun nextLineSkipsGaps() {
        assertEquals(3, nextLyricIndex(timings, 9_000))
        assertEquals(-1, nextLyricIndex(timings, 60_000))
    }
}
