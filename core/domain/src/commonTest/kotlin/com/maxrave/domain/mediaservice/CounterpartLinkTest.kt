package com.maxrave.domain.mediaservice

import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class CounterpartLinkTest {
    private val link =
        CounterpartLink(
            primaryId = "song",
            counterpartId = "omv",
            segments =
                listOf(
                    CounterpartSegment(primaryStartMs = 0, counterpartStartMs = 15_000, durationMs = 60_000),
                    CounterpartSegment(primaryStartMs = 60_000, counterpartStartMs = 80_000, durationMs = 120_000),
                ),
        )

    @AfterTest
    fun tearDown() = CounterpartHints.clear()

    @Test
    fun mapsBothWaysThroughTheMatchingSegment() {
        assertEquals(25_000L, link.mapPosition("song", "omv", 10_000))
        assertEquals(100_000L, link.mapPosition("song", "omv", 80_000))
        assertEquals(10_000L, link.mapPosition("omv", "song", 25_000))
        assertEquals(80_000L, link.mapPosition("omv", "song", 100_000))
    }

    @Test
    fun outsideEverySegmentOrUnrelatedIdsGiveNothing() {
        assertNull(link.mapPosition("omv", "song", 5_000))
        assertNull(link.mapPosition("song", "other", 10_000))
    }

    @Test
    fun hintsWorkFromEitherSide() {
        CounterpartHints.record(link)
        assertEquals("omv", CounterpartHints.counterpartOf("song"))
        assertEquals("song", CounterpartHints.counterpartOf("omv"))
        assertNull(CounterpartHints.counterpartOf("x"))
    }
}
