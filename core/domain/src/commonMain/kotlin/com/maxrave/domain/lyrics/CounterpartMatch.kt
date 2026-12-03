package com.maxrave.domain.lyrics

import com.maxrave.domain.data.model.browse.album.Track

// The quotes must open after a space and close before one, so the apostrophes in "Don't" and "let's" are never read as quotes.
private val QUOTED_TITLE = Regex("""(?:^|\s)['\u2018\u201C"](.+?)['\u2019\u201D"](?=\s|$)""")

private val VIDEO_LABEL =
    Regex("""\s*[(\[][^)\]]*\b(official|video|mv|m/v|lyrics?|visuali[sz]er|performance|audio|teaser)\b[^)\]]*[)\]]""", RegexOption.IGNORE_CASE)

private fun String.songTitleQuery(): String = (QUOTED_TITLE.find(this)?.groupValues?.get(1) ?: this).replace(VIDEO_LABEL, "").trim()

private fun String.songTitleKey(): String = songTitleQuery().lowercase().replace(Regex("\\s+"), " ")

private const val DURATION_MATCH_S = 3

fun String.artistKey(): String =
    lowercase()
        .replace(" - topic", "")
        .replace("vevo", "")
        .filter { it.isLetterOrDigit() }

fun String.artistQueryName(): String {
    val name = replace(Regex("\\s*-\\s*Topic$"), "").trim()
    if (!name.endsWith("VEVO")) return name
    return name.removeSuffix("VEVO").replace(Regex("(?<=\\p{Ll})(?=\\p{Lu})"), " ").trim()
}

private fun String.titleVariants(artistNames: Set<String>): Set<String> {
    val key = songTitleKey()
    val dash = key.indexOf(" - ")
    return setOfNotNull(
        key,
        videoTitleKey(artistNames),
        if (dash > 0) key.substring(dash + 3).trim() else null,
    ).filter(String::isNotEmpty).toSet()
}

class CounterpartCandidate<T>(
    val title: String,
    val artists: List<Pair<String?, String>>,
    val durationSeconds: Int?,
    val item: T,
)

class CounterpartTarget(
    private val titles: Set<String>,
    private val artistIds: Set<String>,
    private val artistNames: Set<String>,
    private val artistKeys: Set<String>,
    private val durationSeconds: Int?,
    val query: String,
    private val versions: Set<VersionMarker>,
) {
    private fun sameArtist(artists: List<Pair<String?, String>>): Boolean =
        artists.any { (id, name) ->
            (id != null && id in artistIds) ||
                name.trim().lowercase() in artistNames ||
                name.artistKey().let { it.isNotEmpty() && it in artistKeys }
        }

    private fun sameLength(seconds: Int?): Boolean =
        durationSeconds != null && durationSeconds > 0 && seconds != null && seconds > 0 &&
            kotlin.math.abs(durationSeconds - seconds) <= DURATION_MATCH_S

    fun <T> pick(candidates: List<CounterpartCandidate<T>>): CounterpartCandidate<T>? {
        val sameRecording = candidates.filter { sameArtist(it.artists) && VersionMarkers.of(it.title) == versions }
        return sameRecording
            .filter { candidate -> candidate.title.titleVariants(artistNames).any { it in titles } }
            .minByOrNull { lengthGap(it.durationSeconds) }
            ?: sameRecording
                .filter { sameLength(it.durationSeconds) }
                .minByOrNull { lengthGap(it.durationSeconds) }
    }

    private fun lengthGap(seconds: Int?): Int =
        if (durationSeconds == null || durationSeconds <= 0 || seconds == null || seconds <= 0) {
            Int.MAX_VALUE
        } else {
            kotlin.math.abs(durationSeconds - seconds)
        }

    companion object {
        fun of(track: Track): CounterpartTarget? {
            val artists = track.artists.orEmpty()
            val artistIds = artists.mapNotNull { it.id?.takeIf(String::isNotBlank) }.toSet()
            val artistNames = artists.map { it.name.trim().lowercase() }.filter(String::isNotEmpty).toSet()
            val artistKeys = artists.map { it.name.artistKey() }.filter(String::isNotEmpty).toSet()
            val titles = track.title.titleVariants(artistNames)
            if (titles.isEmpty() || (artistIds.isEmpty() && artistNames.isEmpty())) return null
            val query = (listOf(track.title.songTitleQuery()) + artists.map { it.name.artistQueryName() }).joinToString(" ")
            return CounterpartTarget(titles, artistIds, artistNames, artistKeys, track.durationSeconds, query, VersionMarkers.of(track.title))
        }
    }
}

fun String.videoTitleKey(artistNames: Set<String>): String {
    val key = songTitleKey()
    val dash = key.indexOf(" - ")
    if (dash <= 0) return key
    val leftArtists = key.substring(0, dash).split(Regex("\\s*(?:,|&|\\bx\\b|\\bfeat\\.?|\\bft\\.?|\\bwith\\b)\\s*")).map(String::trim)
    return if (leftArtists.any { it in artistNames }) key.substring(dash + 3).trim() else key
}
