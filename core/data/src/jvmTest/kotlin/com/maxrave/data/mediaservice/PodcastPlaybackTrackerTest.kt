package com.maxrave.data.mediaservice

import com.maxrave.data.db.PodcastDao
import com.maxrave.domain.data.entities.EpisodeEntity
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.data.player.GenericMediaItem
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.mediaservice.handler.MediaPlayerHandler
import com.maxrave.domain.mediaservice.handler.NowPlayingTrackState
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.SimpleMediaState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.lang.reflect.Proxy
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PodcastPlaybackTrackerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @AfterTest
    fun tearDown() = scope.cancel()

    private inline fun <reified T> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
            when (method.name) {
                "toString" -> "fake ${T::class.simpleName}"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.get(0)
                else -> answer(method.name, args ?: emptyArray())
            }
        } as T

    private fun episode(id: String) =
        Track(
            album = null,
            artists = emptyList(),
            duration = null,
            durationSeconds = null,
            isAvailable = true,
            isExplicit = false,
            likeStatus = null,
            thumbnails = null,
            title = id,
            videoId = id,
            videoType = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE",
            category = null,
            feedbackTokens = null,
            resultType = null,
        )

    @Volatile private var currentId = "previous-song"

    @Volatile private var durationMs = 200_000L

    private val events = CopyOnWriteArrayList<PlayerEvent>()

    private fun tracker(saved: EpisodeEntity): PodcastPlaybackTracker {
        val nowPlaying =
            MutableStateFlow(
                NowPlayingTrackState(GenericMediaItem.EMPTY.copy(mediaId = saved.videoId), episode(saved.videoId), null),
            )
        val player =
            fake<MediaPlayerHandler> { name, args ->
                when (name) {
                    "getNowPlayingState" -> nowPlaying
                    "getSimpleMediaState" -> MutableStateFlow<SimpleMediaState>(SimpleMediaState.Initial)
                    "getCurrentMediaItem" -> GenericMediaItem.EMPTY.copy(mediaId = currentId)
                    "getPlayerDuration" -> durationMs
                    "getProgress" -> 0L
                    "onPlayerEvent" -> events.add(args[0] as PlayerEvent).let { }
                    else -> error("unexpected $name")
                }
            }
        val dao =
            fake<PodcastDao> { name, _ ->
                when (name) {
                    "insertEpisodeIfAbsent", "updateEpisodeProgress" -> Unit
                    "getEpisode" -> saved
                    else -> error("unexpected $name")
                }
            }
        val dataStore =
            fake<DataStoreManager> { name, _ ->
                when (name) {
                    "getString" -> flowOf(null)
                    "getPlaybackSpeed" -> flowOf(1f)
                    "setPlaybackSpeed" -> Unit
                    else -> error("unexpected $name")
                }
            }
        return PodcastPlaybackTracker(player, dao, dataStore, scope)
    }

    @Test
    fun resumeWaitsForTheEpisodesOwnDurationNotThePreviousSongs() =
        runBlocking {
            tracker(EpisodeEntity(videoId = "ep", title = "ep", authorName = "", positionMs = 600_000L)).start()

            delay(800)
            assertTrue(events.isEmpty())

            currentId = "ep"
            durationMs = 3_000_000L
            withTimeout(5_000) { while (events.isEmpty()) delay(50) }

            assertEquals(listOf<PlayerEvent>(PlayerEvent.UpdateProgress(20f)), events.toList())
        }
}
