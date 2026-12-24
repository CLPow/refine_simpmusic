package com.maxrave.data.repository

import com.maxrave.domain.data.entities.PairSongLocalPlaylist
import kotlin.test.Test
import kotlin.test.assertEquals

class PlaylistRowsTest {
    private fun row(id: Int) = PairSongLocalPlaylist(id = id, playlistId = 1, songId = "s$id", position = id)

    @Test
    fun rowsFollowTheShuffledOrder() {
        val wanted = listOf(7, 2, 9, 4)
        val stored = listOf(2, 4, 7, 9).map(::row)
        assertEquals(wanted, stored.inRowOrder(wanted).map { it.id })
    }

    @Test
    fun removingACopyKeepsTheOther() {
        assertEquals(listOf("a", "b"), listOf("a", "b", "a").withoutOneCopy("a", rowsLeft = 1))
    }

    @Test
    fun removingTheLastCopyRemovesTheSong() {
        assertEquals(listOf("b"), listOf("a", "b", "a").withoutOneCopy("a", rowsLeft = 0))
    }

    @Test
    fun tracksAlreadyInStepAreLeftAlone() {
        val tracks = listOf("a", "b")
        assertEquals(tracks, tracks.withoutOneCopy("a", rowsLeft = 1))
    }
}
