package com.maxrave.kotlinytmusicscraper.models

import com.maxrave.kotlinytmusicscraper.models.response.PlayerResponse
import com.maxrave.kotlinytmusicscraper.utils.videostatsQuery
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlaybackTrackingTest {
    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    @Test
    fun readsDelayplayAndFlushSchedule() {
        val tracking =
            json.decodeFromString<PlayerResponse.PlaybackTracking>(
                """
                {"videostatsPlaybackUrl":{"baseUrl":"https://s.youtube.com/api/stats/playback?docid=abc"},
                 "videostatsDelayplayUrl":{"baseUrl":"https://s.youtube.com/api/stats/delayplay?docid=abc","elapsedMediaTimeSeconds":10},
                 "videostatsWatchtimeUrl":{"baseUrl":"https://s.youtube.com/api/stats/watchtime?docid=abc"},
                 "atrUrl":{"baseUrl":"https://s.youtube.com/api/stats/atr?docid=abc","elapsedMediaTimeSeconds":5},
                 "videostatsScheduledFlushWalltimeSeconds":[5,15,25],
                 "videostatsDefaultFlushIntervalSeconds":60}
                """.trimIndent(),
            )
        assertEquals("https://s.youtube.com/api/stats/delayplay?docid=abc", tracking.videostatsDelayplayUrl?.baseUrl)
        assertEquals(10, tracking.videostatsDelayplayUrl?.elapsedMediaTimeSeconds)
        assertEquals(listOf(5, 15, 25), tracking.scheduledFlushSeconds)
        assertEquals(60, tracking.defaultFlushIntervalSeconds)
    }

    @Test
    fun missingScheduleFallsBackToYouTubeDefaults() {
        val tracking =
            json.decodeFromString<PlayerResponse.PlaybackTracking>(
                """{"videostatsPlaybackUrl":{"baseUrl":"p"},"videostatsWatchtimeUrl":{"baseUrl":"w"},"atrUrl":{"baseUrl":"a"}}""",
            )
        assertNull(tracking.videostatsDelayplayUrl)
        assertEquals(listOf(10, 20, 30), tracking.scheduledFlushSeconds)
        assertEquals(40, tracking.defaultFlushIntervalSeconds)
    }

    @Test
    fun queryKeepsParamsTheUrlAlreadyCarries() {
        val query =
            videostatsQuery(
                "https://s.youtube.com/api/stats/watchtime?docid=abc&ns=yt&len=213&el=detailpage",
                listOf("ver" to "2", "cpn" to "CPN", "docid" to "abc", "ns" to "yt", "len" to "212", "st" to "0,30.5", "et" to "12.0,40.2"),
            )
        assertEquals(
            listOf("c" to "WEB_REMIX", "ver" to "2", "cpn" to "CPN", "st" to "0,30.5", "et" to "12.0,40.2"),
            query,
        )
    }

    @Test
    fun queryAddsReferrerForPlaylists() {
        val query = videostatsQuery("https://s.youtube.com/api/stats/playback?docid=abc", listOf("list" to "PL1"))
        assertEquals(
            listOf("c" to "WEB_REMIX", "list" to "PL1", "referrer" to "https://music.youtube.com/playlist?list=PL1"),
            query,
        )
    }
}
