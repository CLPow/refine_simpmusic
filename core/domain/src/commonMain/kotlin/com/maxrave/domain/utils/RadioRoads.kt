package com.maxrave.domain.utils

import com.maxrave.domain.data.model.queue.RadioChip

private val LIVELIER = listOf("mb", "me", "mZ")
private val CALMER = listOf("mX", "mc", "md")
private val NEWER = listOf("iX", "pX")

data class RadioRoads(
    val up: RadioChip?,
    val left: RadioChip?,
    val right: RadioChip?,
    val down: RadioChip?,
) {
    val all: List<RadioChip?> get() = listOf(up, left, right, down)
}

fun List<RadioChip>.toRoads(): RadioRoads {
    val open = filter { !it.isSave && !it.selected }.toMutableList()

    fun take(codes: List<String>): RadioChip? =
        codes.firstNotNullOfOrNull { code -> open.firstOrNull { it.radioCode == code } }?.also { open.remove(it) }

    val up = take(LIVELIER)
    val down = take(CALMER)
    val right = take(NEWER)

    fun next(): RadioChip? = open.removeFirstOrNull()

    val left = next()
    return RadioRoads(up = up ?: next(), left = left, right = right ?: next(), down = down ?: next())
}

private val RadioChip.radioCode: String? get() = playlistId?.takeIf { it.startsWith("RDAT") && it.length > 6 }?.substring(4, 6)
