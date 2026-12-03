package com.maxrave.domain.mediaservice

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

data class CounterpartSegment(
    val primaryStartMs: Long,
    val counterpartStartMs: Long,
    val durationMs: Long,
)

data class CounterpartLink(
    val primaryId: String,
    val counterpartId: String,
    val segments: List<CounterpartSegment>,
) {
    fun mapPosition(
        fromId: String,
        toId: String,
        positionMs: Long,
    ): Long? {
        val forward =
            when {
                fromId == primaryId && toId == counterpartId -> true
                fromId == counterpartId && toId == primaryId -> false
                else -> return null
            }
        for (segment in segments) {
            val from = if (forward) segment.primaryStartMs else segment.counterpartStartMs
            val to = if (forward) segment.counterpartStartMs else segment.primaryStartMs
            if (positionMs >= from && positionMs < from + segment.durationMs) return to + (positionMs - from)
        }
        return null
    }
}

object CounterpartHints {
    private const val KEPT = 400
    private val links = MutableStateFlow<Map<String, CounterpartLink>>(emptyMap())

    fun record(link: CounterpartLink) {
        if (link.primaryId.isBlank() || link.counterpartId.isBlank() || link.primaryId == link.counterpartId) return
        links.update { current ->
            val next = current - link.primaryId - link.counterpartId + (link.primaryId to link) + (link.counterpartId to link)
            if (next.size > KEPT) next.entries.drop(next.size - KEPT).associate { it.key to it.value } else next
        }
    }

    fun linkFor(id: String): CounterpartLink? = links.value[id]

    fun counterpartOf(id: String): String? =
        linkFor(id)?.let { if (it.primaryId == id) it.counterpartId else it.primaryId }

    fun clear() {
        links.value = emptyMap()
    }
}
