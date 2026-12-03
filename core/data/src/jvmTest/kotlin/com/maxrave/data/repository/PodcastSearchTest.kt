package com.maxrave.data.repository

import com.maxrave.domain.utils.Resource
import com.maxrave.kotlinytmusicscraper.models.Album
import com.maxrave.kotlinytmusicscraper.models.Artist
import com.maxrave.kotlinytmusicscraper.models.SongItem
import com.maxrave.kotlinytmusicscraper.models.Thumbnails
import com.maxrave.kotlinytmusicscraper.pages.PodcastItem
import com.maxrave.kotlinytmusicscraper.pages.SearchResult
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull

class PodcastSearchTest {
    private fun show(id: String) = PodcastItem(id = id, title = "Show $id", author = Artist(name = "Host", id = null), thumbnail = Thumbnails(emptyList()))

    private fun episode(id: String) =
        SongItem(
            id = id,
            title = "Episode $id",
            artists = listOf(Artist(name = "1d ago", id = null)),
            album = Album(name = "Show", id = "MPSP1"),
            thumbnail = "",
            musicVideoType = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE",
        )

    private class Pages(
        vararg results: SearchResult,
    ) {
        private val all = results.toList()
        val first: suspend () -> Result<SearchResult> = { Result.success(all.first()) }
        val next: suspend (String) -> Result<SearchResult> = { token ->
            all.getOrNull(token.removePrefix("page-").toInt())?.let { Result.success(it) } ?: Result.failure(IllegalStateException(token))
        }
    }

    @Test
    fun podcastSearchFollowsTwoContinuationsAndDropsRepeats() =
        runBlocking {
            val pages =
                Pages(
                    SearchResult(emptyList(), listOf(show("MPSPa"), show("MPSPb")), continuation = "page-1"),
                    SearchResult(emptyList(), listOf(show("MPSPb"), show("MPSPc")), continuation = "page-2"),
                    SearchResult(emptyList(), listOf(show("MPSPd")), continuation = "page-3"),
                    SearchResult(emptyList(), listOf(show("MPSPe"))),
                )

            val emitted = podcastSearch(pages.first, pages.next).toList()

            assertEquals(2, emitted.size)
            emitted.forEach { assertIs<Resource.Success<*>>(it) }
            assertEquals(listOf("MPSPa", "MPSPb"), emitted[0].data?.map { it.browseId })
            assertEquals(listOf("MPSPa", "MPSPb", "MPSPc", "MPSPd"), emitted[1].data?.map { it.browseId })
        }

    @Test
    fun episodeSearchKeepsTheShowAndDate() =
        runBlocking {
            val pages =
                Pages(
                    SearchResult(listOf(episode("e1"), episode("e2")), emptyList(), continuation = "page-1"),
                    SearchResult(listOf(episode("e2"), episode("e3")), emptyList()),
                )

            val emitted = episodeSearch(pages.first, pages.next).toList()

            assertIs<Resource.Success<*>>(emitted.last())
            val episodes = assertNotNull(emitted.last().data)
            assertEquals(listOf("e1", "e2", "e3"), episodes.map { it.videoId })
            val e1 = episodes.first()
            assertEquals("MPSP1", e1.podcastId)
            assertEquals("Show", e1.podcastTitle)
            assertEquals("1d ago", e1.createdDay)
        }

    @Test
    fun failedFirstPageIsAnError() =
        runBlocking {
            val emitted = episodeSearch({ Result.failure(IllegalStateException("offline")) }, { error("not reached") }).toList()

            assertEquals("offline", assertIs<Resource.Error<*>>(emitted.single()).message)
        }
}
