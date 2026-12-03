package com.maxrave.domain.mediaservice

data class PlayedSegment(
    val startMs: Long,
    val endMs: Long,
)

data class WatchtimeFlush(
    val segments: List<PlayedSegment>,
    val mediaTimeMs: Long,
    val wallTimeMs: Long,
    val playing: Boolean,
    val final: Boolean,
    val nextFlushWallMs: Long?,
)

data class WatchtimeStep(
    val playbackPingDue: Boolean = false,
    val delayplayDue: Boolean = false,
    val flush: WatchtimeFlush? = null,
)

class WatchtimeTracker(
    private val delayplayAfterSeconds: Int?,
    scheduleSeconds: List<Int> = DEFAULT_SCHEDULE_SECONDS,
    intervalSeconds: Int = DEFAULT_INTERVAL_SECONDS,
) {
    private val schedule = scheduleSeconds.filter { it > 0 }
    private val intervalMs = intervalSeconds.coerceAtLeast(0) * 1000L

    var playedMs = 0L
        private set
    var started = false
        private set
    var finished = false
        private set
    var delayplayFired = false
        private set
    var positionMs = 0L
        private set
    var lastWallMs = 0L
        private set

    private var playing = false
    private var openStart: Long? = null
    private val pending = mutableListOf<PlayedSegment>()
    private val history = mutableListOf<PlayedSegment>()
    private var scheduleIndex = 0
    var nextFlushWallMs: Long? = null
        private set

    val playedSegments: List<PlayedSegment>
        get() = (history + listOfNotNull(openStart?.let { PlayedSegment(it, positionMs) })).filter { it.endMs > it.startMs }

    fun onTick(
        wallMs: Long,
        positionMs: Long,
        isPlaying: Boolean,
    ): WatchtimeStep {
        if (finished) return WatchtimeStep()
        val pos = positionMs.coerceAtLeast(0)
        if (!started) {
            lastWallMs = wallMs
            this.positionMs = pos
            if (!isPlaying) return WatchtimeStep()
            started = true
            playing = true
            openStart = pos
            nextFlushWallMs = nextFlushAfter(wallMs)
            return WatchtimeStep(playbackPingDue = true, delayplayDue = checkDelayplay())
        }
        var flush: WatchtimeFlush? = null
        when {
            playing && isPlaying -> advance(wallMs, pos)
            playing && !isPlaying -> {
                advance(wallMs, pos)
                closeOpen()
                playing = false
                nextFlushWallMs = null
                flush = takeFlush(wallMs, final = false)
            }
            !playing && isPlaying -> {
                this.positionMs = pos
                playing = true
                pending += PlayedSegment(pos, pos)
                nextFlushWallMs = nextFlushAfter(wallMs)
                flush = takeFlush(wallMs, final = false)
                openStart = pos
            }
            else -> this.positionMs = pos
        }
        lastWallMs = wallMs
        val due = nextFlushWallMs
        if (flush == null && playing && due != null && wallMs >= due) {
            closeOpen()
            nextFlushWallMs = nextFlushAfter(wallMs)
            flush = takeFlush(wallMs, final = false)
            openStart = this.positionMs
        }
        return WatchtimeStep(delayplayDue = checkDelayplay(), flush = flush)
    }

    fun finish(
        wallMs: Long,
        positionMs: Long? = null,
        durationMs: Long = 0,
    ): WatchtimeStep {
        if (finished || !started) {
            finished = true
            return WatchtimeStep()
        }
        if (playing) {
            if (positionMs != null) advance(wallMs, positionMs.coerceAtLeast(0))
            if (durationMs > 0 && this.positionMs < durationMs && durationMs - this.positionMs <= END_SNAP_MS) {
                playedMs += durationMs - this.positionMs
                this.positionMs = durationMs
            }
        }
        closeOpen()
        if (pending.isEmpty()) pending += PlayedSegment(this.positionMs, this.positionMs)
        lastWallMs = wallMs
        val delayplay = checkDelayplay()
        nextFlushWallMs = null
        val flush = takeFlush(wallMs, final = true)
        finished = true
        return WatchtimeStep(delayplayDue = delayplay, flush = flush)
    }

    private fun advance(
        wallMs: Long,
        pos: Long,
    ) {
        val delta = pos - positionMs
        val allowed = (wallMs - lastWallMs).coerceAtLeast(0) * MAX_RATE + SEEK_TOLERANCE_MS
        when {
            delta < -SEEK_TOLERANCE_MS || delta > allowed -> {
                closeOpen()
                openStart = pos
                positionMs = pos
            }
            delta > 0 -> {
                playedMs += delta
                positionMs = pos
            }
        }
    }

    private fun closeOpen() {
        val start = openStart ?: return
        val segment = PlayedSegment(start, maxOf(start, positionMs))
        pending += segment
        history += segment
        openStart = null
    }

    private fun takeFlush(
        wallMs: Long,
        final: Boolean,
    ): WatchtimeFlush {
        val segments = pending.toList()
        pending.clear()
        val visible = if (segments.size > 1) segments.filter { it.endMs > it.startMs }.ifEmpty { segments.takeLast(1) } else segments
        return WatchtimeFlush(
            segments = visible,
            mediaTimeMs = positionMs,
            wallTimeMs = wallMs,
            playing = playing,
            final = final,
            nextFlushWallMs = nextFlushWallMs,
        )
    }

    private fun nextFlushAfter(wallMs: Long): Long? {
        while (scheduleIndex < schedule.size) {
            val at = schedule[scheduleIndex++] * 1000L
            if (at > wallMs) return at
        }
        return if (intervalMs > 0) wallMs + intervalMs else null
    }

    private fun checkDelayplay(): Boolean {
        val threshold = delayplayAfterSeconds ?: return false
        if (delayplayFired) return false
        val reached = if (threshold > 0) playedMs >= threshold * 1000L else playedMs > 0
        if (reached) delayplayFired = true
        return reached
    }

    companion object {
        val DEFAULT_SCHEDULE_SECONDS = listOf(10, 20, 30)
        const val DEFAULT_INTERVAL_SECONDS = 40
        const val SEEK_TOLERANCE_MS = 1_500L
        const val MAX_RATE = 2.5
        const val END_SNAP_MS = 2_000L
    }
}
