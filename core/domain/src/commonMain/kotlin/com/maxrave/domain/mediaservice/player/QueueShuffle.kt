package com.maxrave.domain.mediaservice.player

import kotlin.random.Random

fun queueShuffleOrder(
    size: Int,
    current: Int,
    autoplayStart: Int?,
    random: Random = Random.Default,
): List<Int> {
    if (size <= 0) return emptyList()
    val userEnd = (autoplayStart ?: size).coerceIn(0, size)
    val pinned = current.takeIf { it in 0 until size }
    val user = (0 until userEnd).filter { it != pinned }.shuffled(random)
    val autoplay = (userEnd until size).filter { it != pinned }
    val (upcomingAutoplay, playedAutoplay) =
        if (pinned != null && pinned >= userEnd) autoplay.partition { it > pinned } else autoplay to emptyList()
    return listOfNotNull(pinned) + user + upcomingAutoplay + playedAutoplay
}

fun appendToShuffleOrder(
    order: List<Int>,
    previousSize: Int,
    newSize: Int,
): List<Int> = if (order.size == previousSize && newSize >= previousSize) order + (previousSize until newSize) else order

fun removeFromShuffleOrder(
    order: List<Int>,
    removed: Int,
): List<Int> = order.filter { it != removed }.map { if (it > removed) it - 1 else it }
