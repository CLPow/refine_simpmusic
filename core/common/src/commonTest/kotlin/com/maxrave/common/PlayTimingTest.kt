package com.maxrave.common

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.TestTimeSource

class PlayTimingTest {
    private val clock = TestTimeSource()
    private val timing = PlayTiming(clock)

    @Test
    fun coldPlayListsEachStepOnce() {
        timing.tap("a")
        clock += 20.milliseconds
        timing.mark("a", PlayTiming.Step.RESOLVE)
        clock += 300.milliseconds
        timing.mark("a", PlayTiming.Step.PLAYER_REPLY)
        clock += 10.milliseconds
        timing.mark("a", PlayTiming.Step.PLAYER_REPLY)
        clock += 100.milliseconds
        assertEquals("a cold: sound after 430 ms, resolve 20, player reply 320", timing.ready("a"))
        assertNull(timing.ready("a"))
    }

    @Test
    fun stepsOfAnotherSongAreIgnored() {
        timing.tap("a")
        timing.mark("b", PlayTiming.Step.RESOLVE)
        assertNull(timing.ready("b"))
        clock += 5.milliseconds
        assertEquals("a cached: sound after 5 ms", timing.ready("a"))
    }

    @Test
    fun aNewTapReplacesTheOldOne() {
        timing.tap("a")
        clock += 50.milliseconds
        timing.tap("b")
        timing.mark("b", PlayTiming.Step.PRELOADED)
        clock += 7.milliseconds
        assertNull(timing.ready("a"))
        assertEquals("b preloaded: sound after 7 ms, preloaded 0", timing.ready("b"))
    }
}
