package com.maxrave.domain.mediaservice

object PodcastPlayback {
    const val SPEED_KEY = "podcast_speed"
    const val EPISODE_VIDEO_TYPE = "MUSIC_VIDEO_TYPE_PODCAST_EPISODE"
    const val MIN_SPEED = 0.25f
    const val MAX_SPEED = 2f
    const val SPEED_STEP = 0.05f

    private const val PLAYED_FRACTION = 0.95
    private const val MIN_RESUME_MS = 5_000L

    fun speedOf(stored: String?): Float = stored?.toFloatOrNull()?.takeIf { it in MIN_SPEED..MAX_SPEED }?.let(::snapSpeed) ?: 1f

    fun snapSpeed(speed: Float): Float {
        val steps = kotlin.math.round((speed.coerceIn(MIN_SPEED, MAX_SPEED) - MIN_SPEED) / SPEED_STEP)
        return kotlin.math.round((MIN_SPEED + steps * SPEED_STEP) * 100f) / 100f
    }

    fun isPlayed(
        positionMs: Long,
        durationMs: Long,
    ): Boolean = durationMs > 0 && positionMs >= durationMs * PLAYED_FRACTION

    fun shouldResume(
        positionMs: Long,
        durationMs: Long,
    ): Boolean = positionMs >= MIN_RESUME_MS && !isPlayed(positionMs, durationMs)
}
