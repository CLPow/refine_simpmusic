package com.maxrave.data.repository

import com.maxrave.data.db.PodcastDao
import com.maxrave.domain.data.entities.EpisodeEntity
import com.maxrave.domain.data.model.podcast.PodcastEpisode
import com.maxrave.domain.data.model.podcast.PodcastShow
import com.maxrave.domain.data.model.searchResult.songs.Artist
import com.maxrave.domain.utils.Resource
import com.maxrave.kotlinytmusicscraper.models.response.BrowseResponse
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PodcastRepositoryImplTest {
    private inline fun <reified T> fake(crossinline answer: (String, Array<Any?>) -> Any?): T =
        Proxy.newProxyInstance(T::class.java.classLoader, arrayOf(T::class.java)) { proxy, method, args ->
            when (method.name) {
                "toString" -> "fake ${T::class.simpleName}"
                "hashCode" -> System.identityHashCode(proxy)
                "equals" -> proxy === args?.get(0)
                else -> answer(method.name, args ?: emptyArray())
            }
        } as T

    private val json =
        Json {
            ignoreUnknownKeys = true
            explicitNulls = false
        }

    private fun showFixture(): BrowseResponse {
        val text =
            requireNotNull(javaClass.classLoader.getResourceAsStream("podcast_show.json")) { "missing fixture" }
                .bufferedReader()
                .use { it.readText() }
        return json.decodeFromString(BrowseResponse.serializer(), text)
    }

    private val browsed = mutableListOf<Pair<String?, String?>>()

    private fun browse(answer: () -> Result<BrowseResponse>) =
        PodcastBrowse { browseId, continuation ->
            browsed += browseId to continuation
            answer()
        }

    private val episodes = mutableMapOf<String, EpisodeEntity>()
    private val inserted = mutableListOf<String>()
    private val savedForLater = mutableMapOf<String, Long?>()

    private val dao =
        fake<PodcastDao> { name, args ->
            when (name) {
                "getEpisode" -> episodes[args[0] as String]
                "insertEpisodeIfAbsent" -> {
                    val entity = args[0] as EpisodeEntity
                    inserted += entity.videoId
                    episodes.putIfAbsent(entity.videoId, entity)
                    Unit
                }
                "updateEpisodeInfo" -> {
                    val id = args[0] as String
                    episodes[id] = episodes.getValue(id).copy(title = args[3] as String, authorName = args[4] as String)
                    Unit
                }
                "setSavedForLater" -> {
                    savedForLater[args[0] as String] = args[1] as Long?
                    Unit
                }
                else -> error("unexpected $name")
            }
        }

    private fun episode(
        id: String,
        title: String = id,
        author: Artist? = null,
    ) = PodcastEpisode(
        videoId = id,
        title = title,
        podcastId = "MPSP1",
        podcastTitle = "Show",
        author = author,
        description = null,
        createdDay = null,
        durationString = "38 min",
        thumbnails = emptyList(),
    )

    @Test
    fun podcastPageIsParsedFromTheBrowseResponse() =
        runBlocking {
            val repository = PodcastRepositoryImpl(dao, browse { Result.success(showFixture()) })

            val result = repository.getPodcast("MPSPPLPNW_gerXa4Pc8S2qoUQc5e8Ir97RLuVW").toList().single()

            val show = assertNotNull(assertIs<Resource.Success<*>>(result).data as? PodcastShow)
            assertEquals("Huberman Lab", show.title)
            assertEquals(listOf("7mEK5wZHpto", "1rn_Clc-MM0"), show.episodes.map { it.videoId })
            assertEquals(listOf<Pair<String?, String?>>("MPSPPLPNW_gerXa4Pc8S2qoUQc5e8Ir97RLuVW" to null), browsed)
        }

    @Test
    fun failedBrowseBecomesAnErrorWithTheMessage() =
        runBlocking {
            val repository = PodcastRepositoryImpl(dao, browse { Result.failure(IllegalStateException("offline")) })

            val result = repository.getPodcast("MPSP1").toList().single()

            assertEquals("offline", assertIs<Resource.Error<*>>(result).message)
        }

    @Test
    fun moreEpisodesUseTheContinuationAndFailQuietly() =
        runBlocking {
            val repository = PodcastRepositoryImpl(dao, browse { Result.failure(IllegalStateException("offline")) })

            assertNull(repository.getMoreEpisodes("MPSP1", "Show", "CONT"))
            assertEquals(listOf<Pair<String?, String?>>(null to "CONT"), browsed)
        }

    @Test
    fun episodeLookupBrowsesTheEpisodePage() =
        runBlocking {
            val repository = PodcastRepositoryImpl(dao, browse { Result.failure(IllegalStateException("offline")) })

            assertNull(repository.getEpisode("abc"))
            assertEquals(listOf<Pair<String?, String?>>("MPEDabc" to null), browsed)
        }

    @Test
    fun ensureEpisodesInsertsOnceAndKeepsAKnownAuthor() =
        runBlocking {
            episodes["old"] = EpisodeEntity(videoId = "old", title = "Old", authorName = "Host Name")
            val repository = PodcastRepositoryImpl(dao, browse { error("no network") })

            repository.ensureEpisodes(listOf(episode("new"), episode("new"), episode("old", title = "Old renamed")))

            assertEquals(listOf("new"), inserted)
            assertEquals("Show", episodes.getValue("new").authorName)
            assertEquals("Old renamed", episodes.getValue("old").title)
            assertEquals("Host Name", episodes.getValue("old").authorName)
        }

    @Test
    fun savingForLaterStoresTheEpisodeAndClearsOnUnsave() =
        runBlocking {
            val repository = PodcastRepositoryImpl(dao, browse { error("no network") })

            repository.setSavedForLater(episode("ep"), saved = true)
            assertNotNull(savedForLater["ep"])
            assertEquals(listOf("ep"), inserted)

            repository.setSavedForLater(episode("ep"), saved = false)
            assertNull(savedForLater["ep"])
            assertEquals(listOf("ep"), inserted)
        }
}
