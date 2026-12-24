package com.maxrave.data.mediaservice

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.resume
import kotlin.test.Test
import kotlin.test.assertEquals

@OptIn(InternalCoroutinesApi::class)
private class ManualClock :
    CoroutineDispatcher(),
    Delay {
    var now = 0L
    private val ready = ArrayDeque<Runnable>()
    private val timers = mutableListOf<Pair<Long, CancellableContinuation<Unit>>>()

    override fun dispatch(
        context: CoroutineContext,
        block: Runnable,
    ) {
        ready += block
    }

    override fun scheduleResumeAfterDelay(
        timeMillis: Long,
        continuation: CancellableContinuation<Unit>,
    ) {
        timers += now + timeMillis to continuation
    }

    fun advance(ms: Long) {
        val end = now + ms
        drain()
        while (true) {
            val next = timers.filter { it.second.isActive && it.first <= end }.minByOrNull { it.first } ?: break
            timers.remove(next)
            now = next.first
            next.second.resume(Unit)
            drain()
        }
        now = end
    }

    private fun drain() {
        while (ready.isNotEmpty()) ready.removeFirst().run()
    }
}

class NetworkResumeWatcherTest {
    private val clock = ManualClock()
    private var online = false
    private var inCall = false
    private var resumed = 0
    private val watcher =
        NetworkResumeWatcher(
            scope = CoroutineScope(clock + Job()),
            isOnline = { online },
            nowMs = { clock.now },
            canResume = { !inCall },
        ) { resumed++ }

    @Test
    fun resumesOnceWhenTheConnectionReturns() {
        watcher.arm()
        clock.advance(60_000)
        assertEquals(0, resumed)
        online = true
        clock.advance(60_000)
        assertEquals(1, resumed)
    }

    @Test
    fun aDisarmedWatcherStaysSilent() {
        watcher.arm()
        clock.advance(10_000)
        watcher.disarm()
        online = true
        clock.advance(120_000)
        assertEquals(0, resumed)
    }

    @Test
    fun waitsForACallToEnd() {
        watcher.arm()
        clock.advance(10_000)
        online = true
        inCall = true
        clock.advance(60_000)
        assertEquals(0, resumed)
        inCall = false
        clock.advance(6_000)
        assertEquals(1, resumed)
    }

    @Test
    fun rearmingDoesNotExtendTheThirtyMinutes() {
        watcher.arm()
        clock.advance(20 * 60_000L)
        watcher.arm()
        clock.advance(15 * 60_000L)
        online = true
        clock.advance(60_000)
        assertEquals(0, resumed)
    }

    @Test
    fun keepsWatchingAfterTheOnlineRetriesRunOut() {
        online = true
        repeat(3) {
            watcher.arm()
            clock.advance(60_000)
        }
        assertEquals(3, resumed)
        watcher.arm()
        clock.advance(60_000)
        assertEquals(3, resumed)
        online = false
        clock.advance(10_000)
        online = true
        clock.advance(10_000)
        assertEquals(4, resumed)
    }
}
