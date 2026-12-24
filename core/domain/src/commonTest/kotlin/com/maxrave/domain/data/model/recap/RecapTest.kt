package com.maxrave.domain.data.model.recap

import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.data.entities.SongPlays
import kotlin.test.Test
import kotlin.test.assertEquals

class RecapTest {
    private fun plays(
        id: String,
        count: Long,
        artists: List<String>,
        album: String? = null,
        type: String = "MUSIC_VIDEO_TYPE_ATV",
    ) = SongPlays(
        SongEntity(
            videoId = id,
            albumId = album?.let { "id$it" },
            albumName = album,
            artistId = artists.map { "id$it" },
            artistName = artists,
            duration = "3:00",
            durationSeconds = 180,
            isAvailable = true,
            isExplicit = false,
            likeStatus = "INDIFFERENT",
            title = id,
            videoType = type,
            category = null,
            resultType = null,
        ),
        count,
        count * 60,
    )

    @Test
    fun ranksSongsArtistsAndAlbums() {
        val recap =
            buildRecap(
                listOf(
                    plays("a", 3, listOf("X"), "one"),
                    plays("b", 5, listOf("Y")),
                    plays("c", 4, listOf("X", "Z"), "one"),
                ),
                listOf(1, 2, 3, 7, 8),
            )
        assertEquals(12, recap.minutes)
        assertEquals(3, recap.longestStreak)
        assertEquals(12, recap.plays)
        assertEquals(listOf("b", "c", "a"), recap.songs.map { it.song.videoId })
        assertEquals(listOf("X" to 7L, "Y" to 5L, "Z" to 4L), recap.artists.map { it.name to it.plays })
        assertEquals(listOf("one" to 7L), recap.albums.map { it.name to it.plays })
    }

    @Test
    fun podcastsAndUnplayedSongsAreLeftOut() {
        val recap = buildRecap(listOf(plays("a", 9, listOf("X"), type = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"), plays("b", 0, listOf("Y"))), emptyList())
        assertEquals(0, recap.longestStreak)
        assertEquals(0, recap.songCount)
        assertEquals(emptyList(), recap.artists)
    }
}
