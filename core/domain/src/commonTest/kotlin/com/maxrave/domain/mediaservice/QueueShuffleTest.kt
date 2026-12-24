package com.maxrave.domain.mediaservice

import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.domain.mediaservice.player.appendToShuffleOrder
import com.maxrave.domain.mediaservice.player.queueShuffleOrder
import com.maxrave.domain.mediaservice.player.removeFromShuffleOrder
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class QueueShuffleTest {
    @Test
    fun currentSongStaysOnTopAndAutoplayTailKeepsItsOrder() {
        val order = queueShuffleOrder(size = 10, current = 2, autoplayStart = 6, random = Random(7))
        assertEquals(2, order.first())
        assertEquals((0 until 10).toSet(), order.toSet())
        assertEquals(10, order.size)
        assertEquals(setOf(0, 1, 3, 4, 5), order.subList(1, 6).toSet())
        assertEquals(listOf(6, 7, 8, 9), order.subList(6, 10))
    }

    @Test
    fun withoutAutoplayTheWholeQueueIsShuffled() {
        val order = queueShuffleOrder(size = 5, current = 0, autoplayStart = null, random = Random(1))
        assertEquals(0, order.first())
        assertEquals((0 until 5).toSet(), order.toSet())
    }

    @Test
    fun playingInsideAutoplayKeepsUpcomingAutoplayNext() {
        val order = queueShuffleOrder(size = 8, current = 6, autoplayStart = 4, random = Random(3))
        assertEquals(6, order.first())
        assertEquals(setOf(0, 1, 2, 3), order.subList(1, 5).toSet())
        assertEquals(listOf(7, 4, 5), order.subList(5, 8))
    }

    @Test
    fun appendingKeepsTheExistingOrder() {
        val order = listOf(2, 0, 1)
        assertEquals(listOf(2, 0, 1, 3, 4), appendToShuffleOrder(order, previousSize = 3, newSize = 5))
        assertEquals(order, appendToShuffleOrder(order, previousSize = 4, newSize = 5))
    }

    @Test
    fun removingASongKeepsTheRestInOrder() {
        assertEquals(listOf(3, 0, 1, 2), removeFromShuffleOrder(listOf(4, 0, 2, 1, 3), removed = 2))
        assertEquals(listOf(0), removeFromShuffleOrder(listOf(1, 0), removed = 1))
    }

    @Test
    fun emptyQueue() {
        assertTrue(queueShuffleOrder(0, 0, null).isEmpty())
    }

    @Test
    fun continuationIsFetchedWhenFewerThanTenRemain() {
        val tracks = List(20) { com.maxrave.domain.data.model.browse.album.Track(
            album = null, artists = null, duration = null, durationSeconds = null, isAvailable = true,
            isExplicit = false, likeStatus = null, thumbnails = null, title = "t$it", videoId = "v$it",
            videoType = null, category = null, feedbackTokens = null, resultType = null, year = null,
        ) }
        val data = QueueData.Data(listTracks = tracks)
        assertFalse(data.needsMoreAfter(9))
        assertTrue(data.needsMoreAfter(10))
        assertTrue(data.needsMoreAfter(19))
        assertFalse(data.needsMoreAfter(20))
    }
}
