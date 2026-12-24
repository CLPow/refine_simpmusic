package com.maxrave.simpmusic.update

import kotlin.test.Test
import kotlin.test.assertEquals

class NewReleasesTest {
    private fun release(
        id: String,
        year: String,
    ) = Release(id, id, year)

    private val page = listOf(release("a", "2026"), release("b", "Single \u2022 2026"), release("c", "2025"), release("d", "null"))

    @Test
    fun firstRunIsSilent() = assertEquals(emptyList(), newReleases(page, null, 2026, 6))

    @Test
    fun onlyUnseenFromThisYear() = assertEquals(listOf("b"), newReleases(page, setOf("a"), 2026, 6).map { it.browseId })

    @Test
    fun januaryStillAcceptsLastYear() = assertEquals(listOf("a", "b"), newReleases(page, emptySet(), 2027, 1).map { it.browseId })
}
