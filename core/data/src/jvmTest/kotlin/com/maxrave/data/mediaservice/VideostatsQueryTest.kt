package com.maxrave.data.mediaservice

import com.maxrave.domain.mediaservice.PlayedSegment
import com.maxrave.domain.repository.VideostatsPing
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull

class VideostatsQueryTest {
    @Test
    fun timesAreSecondsWithOneDecimalLikeYouTubeMusic() {
        assertEquals("0.0", videostatsTime(0))
        assertEquals("12.3", videostatsTime(12_340))
        assertEquals("12.4", videostatsTime(12_350))
        assertEquals("59.9", videostatsTime(59_949))
        assertEquals("60.0", videostatsTime(59_950))
        assertEquals("0.0", videostatsTime(-500))
    }

    @Test
    fun watchtimeCarriesEveryPlayedSegmentAndState() {
        val query =
            VideostatsPing(
                cpn = "CPN",
                videoId = "vid",
                playlistId = null,
                mediaTimeMs = 64_000,
                wallTimeMs = 10_020,
                lengthSeconds = 213,
                playing = true,
                segments = listOf(PlayedSegment(0, 5_000), PlayedSegment(60_000, 64_000)),
                volume = 80,
                muted = false,
                nextFlushWallMs = 20_000,
            ).toQuery().toMap()
        assertEquals("2", query["ver"])
        assertEquals("CPN", query["cpn"])
        assertEquals("vid", query["docid"])
        assertEquals("yt", query["ns"])
        assertEquals("213", query["len"])
        assertEquals("playing", query["state"])
        assertEquals("64.0", query["cmt"])
        assertEquals("10.0", query["rt"])
        assertEquals("0.0,60.0", query["st"])
        assertEquals("5.0,64.0", query["et"])
        assertEquals("80,80", query["volume"])
        assertEquals("0,0", query["muted"])
        assertEquals("20.0", query["rtn"])
        assertNull(query["final"])
        assertNull(query["list"])
        assertNull(query["autoplay"])
    }

    @Test
    fun finalPausedFlushInAnAutoplayedPlaylist() {
        val query =
            VideostatsPing(
                cpn = "CPN",
                videoId = "vid",
                playlistId = "RDAMVMvid",
                mediaTimeMs = 30_000,
                wallTimeMs = 31_000,
                playing = false,
                segments = listOf(PlayedSegment(30_000, 30_000)),
                final = true,
                autoplay = true,
                repeatMode = 2,
            ).toQuery().toMap()
        assertEquals("paused", query["state"])
        assertEquals("1", query["final"])
        assertEquals("RDAMVMvid", query["list"])
        assertEquals("2", query["plloop"])
        assertEquals("1", query["autoplay"])
        assertEquals("1", query["autonav"])
    }

    @Test
    fun playbackPingHasNoStateOrSegments() {
        val query =
            VideostatsPing(cpn = "CPN", videoId = "vid", playlistId = null, mediaTimeMs = 0, wallTimeMs = 900, delaySeconds = 10, nextFlushWallMs = 10_000)
                .toQuery()
                .toMap()
        assertFalse("state" in query)
        assertFalse("st" in query)
        assertEquals("10", query["delay"])
        assertEquals("10.0", query["rtn"])
        assertEquals("0.0", query["cmt"])
    }

    @Test
    fun repeatModesMapToPlaylistLoopCodes() {
        assertEquals("1", plloopFor(0))
        assertEquals("3", plloopFor(1))
        assertEquals("2", plloopFor(2))
        assertNull(plloopFor(null))
    }
}
