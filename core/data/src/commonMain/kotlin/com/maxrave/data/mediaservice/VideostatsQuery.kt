package com.maxrave.data.mediaservice

import com.maxrave.domain.repository.VideostatsPing

internal fun videostatsTime(ms: Long): String {
    val rounded = ms.coerceAtLeast(0) + 50
    return "${rounded / 1000}.${(rounded % 1000) / 100}"
}

internal fun plloopFor(repeatMode: Int?): String? =
    when (repeatMode) {
        0 -> "1"
        1 -> "3"
        2 -> "2"
        else -> null
    }

internal fun VideostatsPing.toQuery(): List<Pair<String, String>> =
    buildList {
        add("ver" to "2")
        add("cpn" to cpn)
        add("docid" to videoId)
        add("ns" to "yt")
        add("el" to "detailpage")
        playlistId?.let { list ->
            if (autoplay) add("autonav" to "1")
            add("list" to list)
            plloopFor(repeatMode)?.let { add("plloop" to it) }
        }
        if (autoplay) add("autoplay" to "1")
        add("rt" to videostatsTime(wallTimeMs))
        lengthSeconds?.takeIf { it > 0 }?.let { add("len" to it.toString()) }
        add("cmt" to videostatsTime(mediaTimeMs))
        playing?.let { add("state" to if (it) "playing" else "paused") }
        if (segments.isNotEmpty()) {
            add("st" to segments.joinToString(",") { videostatsTime(it.startMs) })
            add("et" to segments.joinToString(",") { videostatsTime(it.endMs) })
        }
        val perSegment = segments.size.coerceAtLeast(1)
        muted?.let { add("muted" to List(perSegment) { _ -> if (it) "1" else "0" }.joinToString(",")) }
        volume?.let { add("volume" to List(perSegment) { _ -> it.toString() }.joinToString(",")) }
        delaySeconds?.takeIf { it > 0 }?.let { add("delay" to it.toString()) }
        nextFlushWallMs?.let { add("rtn" to videostatsTime(it)) }
        if (final) add("final" to "1")
    }
