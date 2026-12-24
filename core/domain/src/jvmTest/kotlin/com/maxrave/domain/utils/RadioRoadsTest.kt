package com.maxrave.domain.utils

import com.maxrave.domain.data.model.queue.RadioChip
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RadioRoadsTest {
    private fun chip(
        title: String,
        code: String,
    ) = RadioChip(title, "RDAT${code}vBoq_1knXJc0", null, false)

    private val save = RadioChip("Save", null, null, false)
    private val all = RadioChip("All", "RDAMVMBoq_1knXJc0", null, true)

    @Test
    fun eachRoadGetsItsOwnDirection() {
        val roads =
            listOf(save, all, chip("Popular", "pY"), chip("Discover", "iX"), chip("Party", "me"), chip("Downbeat", "mc"), chip("Upbeat", "mb"))
                .toRoads()
        assertEquals(listOf("Upbeat", "Popular", "Discover", "Downbeat"), roads.all.map { it?.title })
    }

    @Test
    fun missingDirectionsUseWhatYouTubeOffers() {
        val roads = listOf(save, all, chip("Popular", "pY"), chip("Discover", "iX"), chip("2010s", "d0"), chip("Pop", "g9")).toRoads()
        assertEquals(listOf("2010s", "Popular", "Discover", "Pop"), roads.all.map { it?.title })
    }

    @Test
    fun songsWithoutDirectionsHaveNoRoads() {
        assertEquals(listOf(null, null, null, null), listOf(save).toRoads().all)
        assertNull(emptyList<RadioChip>().toRoads().up)
    }
}
