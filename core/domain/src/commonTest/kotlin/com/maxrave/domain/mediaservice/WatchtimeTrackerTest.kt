package com.maxrave.domain.mediaservice

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchtimeTrackerTest {
    private fun WatchtimeTracker.playSeconds(
        fromWall: Int,
        toWall: Int,
        positionAt: (Int) -> Long = { it * 1000L },
    ): List<Pair<Int, WatchtimeStep>> = (fromWall..toWall).map { it to onTick(it * 1000L, positionAt(it), isPlaying = true) }

    @Test
    fun flushesOnTheScheduleThenEveryInterval() {
        val tracker = WatchtimeTracker(delayplayAfterSeconds = null, scheduleSeconds = listOf(10, 20, 30), intervalSeconds = 40)
        val steps = tracker.playSeconds(0, 115)
        assertTrue(steps.first().second.playbackPingDue)
        assertEquals(1, steps.count { it.second.playbackPingDue })
        val flushes = steps.filter { it.second.flush != null }
        assertEquals(listOf(10, 20, 30, 70, 110), flushes.map { it.first })
        val first = flushes[0].second.flush!!
        assertEquals(listOf(PlayedSegment(0, 10_000)), first.segments)
        assertEquals(20_000L, first.nextFlushWallMs)
        assertEquals(10_000L, first.mediaTimeMs)
        assertTrue(first.playing)
        assertFalse(first.final)
        assertEquals(listOf(PlayedSegment(10_000, 20_000)), flushes[1].second.flush!!.segments)
        assertEquals(110_000L, flushes[3].second.flush!!.nextFlushWallMs)
    }

    @Test
    fun aSeekStartsANewSegment() {
        val tracker = WatchtimeTracker(delayplayAfterSeconds = null)
        val steps = tracker.playSeconds(0, 10) { wall -> if (wall <= 5) wall * 1000L else 54_000L + wall * 1000L }
        val flush = steps.last().second.flush!!
        assertEquals(listOf(PlayedSegment(0, 5_000), PlayedSegment(60_000, 64_000)), flush.segments)
        assertEquals(9_000L, tracker.playedMs)
    }

    @Test
    fun pauseFlushesAndStopsTheScheduleUntilResume() {
        val tracker = WatchtimeTracker(delayplayAfterSeconds = null)
        tracker.playSeconds(0, 4)
        val pause = tracker.onTick(5_000, 4_500, isPlaying = false).flush!!
        assertEquals(listOf(PlayedSegment(0, 4_500)), pause.segments)
        assertFalse(pause.playing)
        assertNull(pause.nextFlushWallMs)
        for (wall in 6..24) assertNull(tracker.onTick(wall * 1000L, 4_500, isPlaying = false).flush)
        val resume = tracker.onTick(25_000, 4_500, isPlaying = true).flush!!
        assertTrue(resume.playing)
        assertEquals(listOf(PlayedSegment(4_500, 4_500)), resume.segments)
        assertEquals(30_000L, resume.nextFlushWallMs)
        val next = tracker.playSeconds(26, 30) { wall -> 4_500L + (wall - 25) * 1000L }.last().second.flush!!
        assertEquals(listOf(PlayedSegment(4_500, 9_500)), next.segments)
    }

    @Test
    fun delayplayFiresOnceAfterEnoughPlayedTime() {
        val tracker = WatchtimeTracker(delayplayAfterSeconds = 10)
        val steps = tracker.playSeconds(0, 3) + tracker.playSeconds(4, 20) { wall -> 100_000L + wall * 1000L }
        val fired = steps.filter { it.second.delayplayDue }.map { it.first }
        assertEquals(listOf(11), fired)
        assertTrue(tracker.delayplayFired)
    }

    @Test
    fun zeroDelayplayFiresOnFirstPlayedTimeAndNullNever() {
        val zero = WatchtimeTracker(delayplayAfterSeconds = 0)
        assertEquals(listOf(1), zero.playSeconds(0, 5).filter { it.second.delayplayDue }.map { it.first })
        val none = WatchtimeTracker(delayplayAfterSeconds = null)
        assertTrue(none.playSeconds(0, 60).none { it.second.delayplayDue })
    }

    @Test
    fun finishSendsAFinalFlushSnappedToTheEnd() {
        val tracker = WatchtimeTracker(delayplayAfterSeconds = null)
        tracker.playSeconds(0, 15)
        val final = tracker.finish(16_000, positionMs = null, durationMs = 16_500).flush!!
        assertTrue(final.final)
        assertEquals(listOf(PlayedSegment(10_000, 16_500)), final.segments)
        assertEquals(16_500L, final.mediaTimeMs)
        assertTrue(tracker.finished)
        assertEquals(WatchtimeStep(), tracker.onTick(17_000, 17_000, isPlaying = true))
        assertNull(tracker.finish(18_000).flush)
    }

    @Test
    fun finishAfterPauseSendsAnEmptySegmentAtThePosition() {
        val tracker = WatchtimeTracker(delayplayAfterSeconds = null)
        tracker.playSeconds(0, 4)
        tracker.onTick(5_000, 4_000, isPlaying = false)
        val final = tracker.finish(8_000).flush!!
        assertEquals(listOf(PlayedSegment(4_000, 4_000)), final.segments)
        assertFalse(final.playing)
        assertEquals(listOf(PlayedSegment(0, 4_000)), tracker.playedSegments)
    }

    @Test
    fun nothingIsReportedBeforePlaybackStarts() {
        val tracker = WatchtimeTracker(delayplayAfterSeconds = 0)
        assertEquals(WatchtimeStep(), tracker.onTick(0, 0, isPlaying = false))
        assertNull(tracker.finish(1_000).flush)
    }
}
