package com.maxrave.data.repository

import com.maxrave.domain.data.entities.PairSongLocalPlaylist

internal fun List<PairSongLocalPlaylist>.inRowOrder(rowIds: List<Int>): List<PairSongLocalPlaylist> {
    val rank = rowIds.withIndex().associate { (index, id) -> id to index }
    return sortedBy { rank[it.id] ?: Int.MAX_VALUE }
}

internal fun List<String>.withoutOneCopy(
    videoId: String,
    rowsLeft: Int,
): List<String> =
    when {
        rowsLeft == 0 -> filterNot { it == videoId }
        count { it == videoId } > rowsLeft -> toMutableList().apply { removeAt(lastIndexOf(videoId)) }
        else -> this
    }
