package com.maxrave.media3.service.callback

internal sealed interface SpokenRequest {
    data object Liked : SpokenRequest

    data object Downloads : SpokenRequest

    data class Named(
        val index: Int,
    ) : SpokenRequest
}

private val LIKED_PHRASES =
    setOf("liked music", "liked songs", "liked song", "likes", "liked", "favorites", "favourites", "favorite songs", "favourite songs")
private val DOWNLOAD_PHRASES =
    setOf("downloads", "downloaded", "downloaded songs", "downloaded music", "offline songs", "offline music")
private val PLAYLIST_WORD = Regex("""\bplaylists?\b""")
private val LEADING_WORDS = Regex("""^(?:(?:play|start|shuffle|my|the|from)\s+)+""")

private fun String.spoken(): String =
    lowercase()
        .replace(Regex("""[^\p{L}\p{N}]+"""), " ")
        .trim()
        .replace(LEADING_WORDS, "")
        .trim()

internal fun matchSpokenRequest(
    query: String,
    playlistFocus: String?,
    names: List<String>,
): SpokenRequest? {
    val asked = query.spoken()
    val withoutWord = asked.replace(PLAYLIST_WORD, " ").replace(Regex("""\s+"""), " ").trim().replace(LEADING_WORDS, "")
    if (withoutWord in LIKED_PHRASES) return SpokenRequest.Liked
    if (withoutWord in DOWNLOAD_PHRASES) return SpokenRequest.Downloads
    val wanted = playlistFocus?.spoken()?.takeIf { it.isNotEmpty() } ?: withoutWord.takeIf { asked != withoutWord } ?: return null
    if (wanted.isEmpty()) return null
    if (wanted in LIKED_PHRASES) return SpokenRequest.Liked
    if (wanted in DOWNLOAD_PHRASES) return SpokenRequest.Downloads
    val spokenNames = names.map { it.spoken().replace(PLAYLIST_WORD, " ").replace(Regex("""\s+"""), " ").trim() }
    val exact = spokenNames.indexOf(wanted)
    if (exact >= 0) return SpokenRequest.Named(exact)
    return spokenNames
        .withIndex()
        .filter { (_, name) -> name.isNotEmpty() && " $name ".contains(" $wanted ") }
        .minByOrNull { it.value.length }
        ?.let { SpokenRequest.Named(it.index) }
}
