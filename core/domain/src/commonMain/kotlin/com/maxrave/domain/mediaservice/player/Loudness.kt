package com.maxrave.domain.mediaservice.player

import kotlin.math.pow

fun loudnessGain(loudnessDb: Float?): Float {
    if (loudnessDb == null || loudnessDb.isNaN() || loudnessDb <= 0f) return 1f
    return 10.0.pow(-loudnessDb / 20.0).toFloat().coerceIn(0f, 1f)
}
