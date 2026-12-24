package com.maxrave.common

import kotlin.concurrent.atomics.AtomicReference
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.time.TimeSource

@OptIn(ExperimentalAtomicApi::class)
class PlayTiming(
    private val clock: TimeSource = TimeSource.Monotonic,
) {
    enum class Step(
        val label: String,
    ) {
        PRELOADED("preloaded"),
        RESOLVE("resolve"),
        PLAYER_REPLY("player reply"),
        EXTRACTED("extracted"),
        LINK_CHECKED("link checked"),
        RESOLVED("resolved"),
    }

    private class Play(
        val videoId: String,
        val start: kotlin.time.TimeMark,
        val steps: List<Pair<Step, Long>> = emptyList(),
    )

    private val current = AtomicReference<Play?>(null)

    fun tap(videoId: String) {
        current.store(Play(videoId, clock.markNow()))
    }

    fun mark(
        videoId: String,
        step: Step,
    ) {
        while (true) {
            val play = current.load() ?: return
            if (play.videoId != videoId || play.steps.any { it.first == step }) return
            val next = Play(play.videoId, play.start, play.steps + (step to play.start.elapsedNow().inWholeMilliseconds))
            if (current.compareAndSet(play, next)) return
        }
    }

    fun ready(videoId: String): String? {
        val play = current.load() ?: return null
        if (play.videoId != videoId || !current.compareAndSet(play, null)) return null
        val total = play.start.elapsedNow().inWholeMilliseconds
        val steps = play.steps.map { it.first }
        val kind =
            when {
                Step.PRELOADED in steps -> "preloaded"
                Step.PLAYER_REPLY in steps -> "cold"
                Step.RESOLVE in steps -> "stored link"
                else -> "cached"
            }
        val detail = play.steps.joinToString("") { (step, at) -> ", ${step.label} $at" }
        return "$videoId $kind: sound after $total ms$detail"
    }

    companion object {
        val shared = PlayTiming()
    }
}
