package com.maxrave.data.mediaservice

import com.maxrave.data.platform.hasValidatedInternet
import com.maxrave.logger.Logger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.time.Clock
import kotlin.time.ExperimentalTime

private const val TAG = "NetworkResume"

private const val POLL_MS = 3_000L

private const val MAX_WAIT_MS = 30 * 60 * 1000L

private val ONLINE_RETRY_DELAYS_MS = longArrayOf(5_000L, 15_000L, 45_000L)

@OptIn(ExperimentalTime::class)
class NetworkResumeWatcher(
    private val scope: CoroutineScope,
    private val isOnline: suspend () -> Boolean = { withContext(Dispatchers.IO) { hasValidatedInternet() } },
    private val nowMs: () -> Long = { Clock.System.now().toEpochMilliseconds() },
    private val canResume: () -> Boolean = { true },
    private val resume: () -> Unit,
) {
    private var job: Job? = null
    private var onlineRetries = 0
    private var firstFailureAt: Long? = null

    fun arm() {
        job?.cancel()
        val startedAt = nowMs()
        val deadline = (firstFailureAt ?: startedAt.also { firstFailureAt = it }) + MAX_WAIT_MS
        job =
            scope.launch {
                var seenOffline = false
                while (true) {
                    delay(POLL_MS)
                    val now = nowMs()
                    if (now >= deadline) return@launch
                    if (!isOnline()) {
                        seenOffline = true
                        continue
                    }
                    if (!canResume()) continue
                    if (!seenOffline) {
                        val retryDelay = ONLINE_RETRY_DELAYS_MS.getOrNull(onlineRetries) ?: continue
                        if (now - startedAt < retryDelay) continue
                        onlineRetries++
                    }
                    Logger.w(TAG, "Resuming ${(now - startedAt) / 1000}s after a network error (was offline: $seenOffline)")
                    resume()
                    return@launch
                }
            }
    }

    fun disarm() {
        job?.cancel()
        job = null
        onlineRetries = 0
        firstFailureAt = null
    }
}
