package com.maxrave.data.mediaservice

import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.manager.DataStoreManager.Values.TRUE
import com.maxrave.domain.mediaservice.PlayedSegment
import com.maxrave.domain.mediaservice.WatchtimeFlush
import com.maxrave.domain.mediaservice.WatchtimeStep
import com.maxrave.domain.mediaservice.WatchtimeTracker
import com.maxrave.domain.repository.PlaybackPingStatus
import com.maxrave.domain.repository.PlaybackTracking
import com.maxrave.domain.repository.StreamRepository
import com.maxrave.domain.repository.VideostatsPing
import com.maxrave.logger.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.time.TimeSource

private const val TAG = "PlaybackReporter"

private const val KEY_PENDING_LISTENS = "pending_listens_v1"

class PlaybackReporter(
    private val streamRepository: StreamRepository,
    private val dataStoreManager: DataStoreManager,
    private val scope: CoroutineScope,
    private val onHeard: suspend (videoId: String, seconds: Int, newPlay: Boolean) -> Unit,
) {
    private var job: Job? = null
    private var heardJob: Job? = null
    private val pendingMutex = Mutex()

    fun start(
        videoId: String,
        playlistId: String?,
        positionMs: () -> Long,
        durationMs: () -> Long,
        isPlaying: () -> Boolean,
        volume: () -> Int = { 100 },
        muted: () -> Boolean = { false },
        autoplay: Boolean = false,
        repeatMode: () -> Int? = { null },
    ) {
        heardJob?.cancel()
        heardJob = scope.launch { countHeard(videoId, isPlaying) }
        job?.cancel()
        job =
            scope.launch {
                if (!enabled()) return@launch
                val session =
                    Session(
                        videoId = videoId,
                        playlistId = youTubePlaylistId(playlistId),
                        positionMs = positionMs,
                        durationMs = durationMs,
                        isPlaying = isPlaying,
                        volume = volume,
                        muted = muted,
                        autoplay = autoplay,
                        repeatMode = repeatMode,
                    )
                try {
                    session.run()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.w(TAG, "Reporting $videoId failed: ${e.message}")
                }
            }
    }

    fun stop() {
        heardJob?.cancel()
        heardJob = null
        job?.cancel()
        job = null
    }

    private suspend fun countHeard(
        videoId: String,
        isPlaying: () -> Boolean,
    ) {
        var heardMs = 0L
        var counted = false

        suspend fun save() {
            val seconds = (heardMs / 1000).toInt()
            if (seconds == 0) return
            heardMs -= seconds * 1000L
            try {
                onHeard(videoId, seconds, !counted && seconds * 1000L >= SAVE_HEARD_MS)
                if (seconds * 1000L >= SAVE_HEARD_MS) counted = true
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.w(TAG, "Listening time for $videoId was not saved: ${e.message}")
            }
        }
        try {
            var last = TimeSource.Monotonic.markNow()
            while (scope.isActive) {
                delay(OBSERVE_MS)
                val elapsed = last.elapsedNow().inWholeMilliseconds
                last = TimeSource.Monotonic.markNow()
                if (isPlaying()) heardMs += elapsed.coerceAtMost(MAX_TICK_MS)
                if (heardMs >= SAVE_HEARD_MS) save()
            }
        } finally {
            withContext(NonCancellable) { save() }
        }
    }

    private suspend fun enabled() = dataStoreManager.sendBackToGoogle.firstOrNull() == TRUE

    private inner class Session(
        val videoId: String,
        val playlistId: String?,
        val positionMs: () -> Long,
        val durationMs: () -> Long,
        val isPlaying: () -> Boolean,
        val volume: () -> Int,
        val muted: () -> Boolean,
        val autoplay: Boolean,
        val repeatMode: () -> Int?,
    ) {
        private val clock = TimeSource.Monotonic.markNow()
        private var tracking: PlaybackTracking? = null
        private lateinit var tracker: WatchtimeTracker
        private var lastDurationMs = 0L
        private var playbackAccepted = false
        private var unreachable = false
        private var silenced = false
        private var atrSent = false
        private var delayplayOwed = false
        private var nextDelayplayTryMs = 0L

        private fun wallMs() = clock.elapsedNow().inWholeMilliseconds

        suspend fun run() {
            val tracking = streamRepository.getPlaybackTracking(videoId)
            this.tracking = tracking
            if (tracking == null) {
                Logger.w(TAG, "No tracking URLs for $videoId; keeping the listen to send later")
                unreachable = true
            }
            tracker =
                WatchtimeTracker(
                    delayplayAfterSeconds = tracking?.takeIf { it.delayplayUrl != null }?.delayplayAfterSeconds,
                    scheduleSeconds = tracking?.scheduledFlushSeconds ?: WatchtimeTracker.DEFAULT_SCHEDULE_SECONDS,
                    intervalSeconds = tracking?.defaultFlushIntervalSeconds ?: WatchtimeTracker.DEFAULT_INTERVAL_SECONDS,
                )
            try {
                while (scope.isActive && !silenced) {
                    delay(OBSERVE_MS)
                    val position = positionMs()
                    val duration = durationMs()
                    val playing = isPlaying()
                    if (duration > 0) lastDurationMs = duration
                    val ended = tracker.started && !playing && duration > 0 && position >= duration - END_MARGIN_MS
                    if (ended) {
                        handle(tracker.finish(wallMs(), position, duration))
                        Logger.d(TAG, "Finished $videoId")
                        return
                    }
                    handle(tracker.onTick(wallMs(), position, playing))
                }
            } finally {
                withContext(NonCancellable) {
                    if (!silenced && !tracker.finished) handle(tracker.finish(wallMs(), null, lastDurationMs))
                    if (!silenced && !playbackAccepted && tracker.playedMs >= MIN_QUEUED_LISTEN_MS) {
                        addPending(PendingListen(videoId, playlistId, tracker.playedMs, tracker.lastWallMs, tracker.playedSegments))
                    }
                }
            }
        }

        private suspend fun handle(step: WatchtimeStep) {
            val tracking = tracking ?: return
            if (silenced || unreachable) return
            if (step.playbackPingDue || step.delayplayDue || step.flush != null) {
                if (!enabled()) {
                    silenced = true
                    return
                }
            }
            if (step.playbackPingDue && !sendPlayback(tracking)) return
            if (!playbackAccepted) return
            if (step.delayplayDue) delayplayOwed = true
            if (delayplayOwed && wallMs() >= nextDelayplayTryMs) {
                val code = streamRepository.sendDelayplayPing(tracking, ping(tracking, null))
                if (code == 0) {
                    nextDelayplayTryMs = wallMs() + RETRY_DELAY_MS
                } else {
                    delayplayOwed = false
                    Logger.d(TAG, "Delayplay for $videoId answered $code")
                }
            }
            if (!atrSent && tracker.playedMs >= ATR_AFTER_MS) {
                atrSent = true
                streamRepository.sendAtrPing(tracking, playlistId)
            }
            step.flush?.let { streamRepository.sendWatchtimePing(tracking, ping(tracking, it)) }
        }

        private suspend fun sendPlayback(tracking: PlaybackTracking): Boolean {
            var code = streamRepository.sendPlaybackPing(tracking, playbackPing(tracking))
            if (code in PlaybackPingStatus.NO_ACCOUNT_CODES) {
                Logger.w(TAG, "Not reporting $videoId: no signed-in account ($code)")
                silenced = true
                return false
            }
            if (code !in 200..299) {
                delay(RETRY_DELAY_MS)
                code = streamRepository.sendPlaybackPing(tracking, playbackPing(tracking))
            }
            if (code !in 200..299) {
                Logger.w(TAG, "Playback ping for $videoId rejected ($code)")
                if (code == 0) unreachable = true else silenced = true
                return false
            }
            playbackAccepted = true
            Logger.d(TAG, "Reporting $videoId")
            scope.launch { flushPending() }
            return true
        }

        private fun playbackPing(tracking: PlaybackTracking) =
            ping(tracking, null).copy(
                nextFlushWallMs = tracker.nextFlushWallMs,
                delaySeconds = tracking.delayplayAfterSeconds.takeIf { tracking.delayplayUrl != null },
            )

        private fun ping(
            tracking: PlaybackTracking,
            flush: WatchtimeFlush?,
        ) = VideostatsPing(
            cpn = tracking.cpn,
            videoId = videoId,
            playlistId = playlistId,
            mediaTimeMs = flush?.mediaTimeMs ?: tracker.positionMs,
            wallTimeMs = flush?.wallTimeMs ?: wallMs(),
            lengthSeconds = lastDurationMs.takeIf { it > 0 }?.div(1000),
            playing = flush?.playing,
            segments = flush?.segments.orEmpty(),
            final = flush?.final == true,
            volume = volume(),
            muted = muted(),
            autoplay = autoplay,
            repeatMode = repeatMode(),
            nextFlushWallMs = flush?.nextFlushWallMs,
        )
    }

    private data class PendingListen(
        val videoId: String,
        val playlistId: String?,
        val playedMs: Long,
        val wallMs: Long,
        val segments: List<PlayedSegment>,
    ) {
        fun encode() =
            listOf(
                FORMAT_V2,
                videoId,
                playlistId.orEmpty(),
                playedMs.toString(),
                wallMs.toString(),
                segments.takeLast(MAX_PENDING_SEGMENTS).joinToString(";") { "${it.startMs}-${it.endMs}" },
            ).joinToString("|")

        companion object {
            private const val FORMAT_V2 = "2"
            private const val MAX_PENDING_SEGMENTS = 50

            fun decode(line: String): PendingListen? {
                val parts = line.split("|")
                if (parts.size == 6 && parts[0] == FORMAT_V2 && parts[1].isNotBlank()) {
                    val segments =
                        parts[5].split(";").filter { it.isNotBlank() }.map { range ->
                            val bounds = range.split("-").mapNotNull { it.toLongOrNull() }
                            if (bounds.size != 2) return null
                            PlayedSegment(bounds[0], bounds[1])
                        }
                    return PendingListen(
                        videoId = parts[1],
                        playlistId = parts[2].ifBlank { null },
                        playedMs = parts[3].toLongOrNull() ?: return null,
                        wallMs = parts[4].toLongOrNull() ?: return null,
                        segments = segments,
                    )
                }
                if (parts.size != 4 || parts[0].isBlank()) return null
                val playedMs = ((parts[2].toFloatOrNull() ?: return null) * 1000).toLong()
                return PendingListen(parts[0], parts[1].ifBlank { null }, playedMs, playedMs, listOf(PlayedSegment(0, playedMs)))
            }
        }
    }

    private suspend fun readPending(): List<PendingListen> =
        dataStoreManager.getString(KEY_PENDING_LISTENS).firstOrNull().orEmpty()
            .lines()
            .mapNotNull { PendingListen.decode(it) }

    private suspend fun writePending(list: List<PendingListen>) {
        dataStoreManager.putString(KEY_PENDING_LISTENS, list.joinToString("\n") { it.encode() })
    }

    private suspend fun addPending(listen: PendingListen) =
        pendingMutex.withLock {
            writePending((readPending() + listen).takeLast(MAX_PENDING))
            Logger.d(TAG, "Kept listen of ${listen.videoId} (${listen.playedMs / 1000} s) to send later")
        }

    private suspend fun flushPending() =
        pendingMutex.withLock {
            val pending = readPending()
            if (pending.isEmpty()) return@withLock
            val left = mutableListOf<PendingListen>()
            pending.forEachIndexed { index, listen ->
                if (index >= FLUSH_BATCH) {
                    left += listen
                    return@forEachIndexed
                }
                val outcome =
                    try {
                        sendPending(listen)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        PendingOutcome.KEEP
                    }
                if (outcome == PendingOutcome.KEEP) left += listen
            }
            writePending(left)
            Logger.d(TAG, "Sent ${pending.size - left.size} kept listen(s), ${left.size} left")
        }

    private enum class PendingOutcome { SENT, DROP, KEEP }

    private suspend fun sendPending(listen: PendingListen): PendingOutcome {
        if (!enabled()) return PendingOutcome.KEEP
        val tracking = streamRepository.getPlaybackTracking(listen.videoId) ?: return PendingOutcome.DROP
        val end = listen.segments.lastOrNull()?.endMs ?: listen.playedMs
        val base =
            VideostatsPing(
                cpn = tracking.cpn,
                videoId = listen.videoId,
                playlistId = listen.playlistId,
                mediaTimeMs = listen.segments.firstOrNull()?.startMs ?: 0,
                wallTimeMs = 0,
                volume = 100,
                muted = false,
            )
        val delaySeconds = tracking.delayplayAfterSeconds.takeIf { tracking.delayplayUrl != null }
        val playback = streamRepository.sendPlaybackPing(tracking, base.copy(delaySeconds = delaySeconds))
        if (playback !in 200..299) {
            return if (playback in 400..499 && playback != 401 && playback != 403 && playback != 429) PendingOutcome.DROP else PendingOutcome.KEEP
        }
        if (delaySeconds != null && listen.playedMs > 0 && listen.playedMs >= delaySeconds * 1000L) {
            streamRepository.sendDelayplayPing(tracking, base.copy(mediaTimeMs = end, wallTimeMs = listen.wallMs))
        }
        streamRepository.sendWatchtimePing(
            tracking,
            base.copy(
                mediaTimeMs = end,
                wallTimeMs = listen.wallMs,
                playing = false,
                segments = listen.segments.ifEmpty { listOf(PlayedSegment(end, end)) },
                final = true,
            ),
        )
        return PendingOutcome.SENT
    }

    private companion object {
        const val OBSERVE_MS = 1_000L
        const val MAX_TICK_MS = 5_000L
        const val SAVE_HEARD_MS = 15_000L
        const val RETRY_DELAY_MS = 3_000L
        const val END_MARGIN_MS = 1_000L
        const val ATR_AFTER_MS = 5_000L
        const val MIN_QUEUED_LISTEN_MS = 10_000L
        const val MAX_PENDING = 30
        const val FLUSH_BATCH = 5

        val YOUTUBE_LIST_PREFIXES = listOf("PL", "OLAK", "RD", "LM", "UU", "OL", "MPRE")

        fun youTubePlaylistId(id: String?): String? {
            val bare = id?.removePrefix("VL") ?: return null
            return bare.takeIf { b -> YOUTUBE_LIST_PREFIXES.any { b.startsWith(it) } }
        }
    }
}
