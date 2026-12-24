package com.maxrave.media3.service.callback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpokenRequestTest {
    private val names = listOf("Road Trip 2026", "Road Trip", "K-Pop Mix", "\u5468\u6770\u4f26")

    @Test
    fun likedAndDownloads() {
        assertEquals(SpokenRequest.Liked, matchSpokenRequest("my liked songs", null, names))
        assertEquals(SpokenRequest.Liked, matchSpokenRequest("Play my liked music playlist", null, names))
        assertEquals(SpokenRequest.Downloads, matchSpokenRequest("my downloads", null, names))
    }

    @Test
    fun namedPlaylists() {
        assertEquals(SpokenRequest.Named(1), matchSpokenRequest("road trip playlist", null, names))
        assertEquals(SpokenRequest.Named(2), matchSpokenRequest("my playlist k-pop mix", null, names))
        assertEquals(SpokenRequest.Named(3), matchSpokenRequest("anything", "\u5468\u6770\u4f26", names))
        assertEquals(SpokenRequest.Named(2), matchSpokenRequest("the pop playlist", null, names))
    }

    @Test
    fun songsStaySongs() {
        assertNull(matchSpokenRequest("road trip", null, names))
        assertNull(matchSpokenRequest("liked by you", null, names))
        assertNull(matchSpokenRequest("jazz playlist", null, names))
        assertNull(matchSpokenRequest("playlist", null, names))
    }
}
