package com.maxrave.domain.mediaservice

import com.maxrave.domain.mediaservice.player.loudnessGain
import kotlin.test.Test
import kotlin.test.assertEquals

class LoudnessTest {
    @Test
    fun loudTracksAreTurnedDown() {
        assertEquals(0.5012f, loudnessGain(6f), 0.0005f)
        assertEquals(0.1f, loudnessGain(20f), 0.0005f)
    }

    @Test
    fun quietOrUnknownTracksAreNeverBoosted() {
        assertEquals(1f, loudnessGain(-4.2f))
        assertEquals(1f, loudnessGain(0f))
        assertEquals(1f, loudnessGain(null))
        assertEquals(1f, loudnessGain(Float.NaN))
    }
}
