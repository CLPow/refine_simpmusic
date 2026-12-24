package com.maxrave.simpmusic.update

data class Release(
    val browseId: String,
    val title: String,
    val year: String,
)

private val YEAR = Regex("""\b(?:19|20)\d{2}\b""")

fun newReleases(
    current: List<Release>,
    seen: Set<String>?,
    year: Int,
    month: Int,
): List<Release> {
    if (seen == null) return emptyList()
    val oldest = if (month == 1) year - 1 else year
    return current
        .distinctBy { it.browseId }
        .filter { release ->
            release.browseId !in seen && (YEAR.find(release.year)?.value?.toInt() ?: return@filter false) >= oldest
        }
}
