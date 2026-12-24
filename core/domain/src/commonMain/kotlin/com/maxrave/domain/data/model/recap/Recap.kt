package com.maxrave.domain.data.model.recap

import com.maxrave.domain.data.entities.SongEntity
import com.maxrave.domain.data.entities.SongPlays
import com.maxrave.domain.utils.MusicVideoType

data class Recap(
    val plays: Long,
    val minutes: Long,
    val days: List<Long>,
    val longestStreak: Int,
    val songCount: Int,
    val songs: List<RecapSong>,
    val artists: List<RecapEntry>,
    val albums: List<RecapEntry>,
)

data class RecapSong(
    val song: SongEntity,
    val plays: Long,
    val minutes: Long,
)

data class RecapEntry(
    val id: String?,
    val name: String,
    val artwork: String?,
    val plays: Long,
    val seconds: Long,
) {
    val minutes: Long get() = seconds / 60
}

private const val TOP_SONGS = 50
private const val TOP_ENTRIES = 10

fun buildRecap(
    listens: List<SongPlays>,
    days: List<Long>,
): Recap {
    val music =
        listens
            .filter { it.plays > 0 && !MusicVideoType.isPodcast(it.song.videoType) }
            .sortedWith(compareByDescending<SongPlays> { it.plays }.thenBy { it.song.title })
    val artists = LinkedHashMap<String, RecapEntry>()
    val albums = LinkedHashMap<String, RecapEntry>()
    music.forEach { (song, plays, seconds) ->
        song.artistName.orEmpty().forEachIndexed { index, name ->
            if (name.isBlank()) return@forEachIndexed
            val id = song.artistId?.getOrNull(index)?.takeIf { it.isNotBlank() }
            artists.add(id ?: name.lowercase(), RecapEntry(id, name, song.thumbnails, plays, seconds))
        }
        val album = song.albumName
        if (!album.isNullOrBlank()) {
            val id = song.albumId?.takeIf { it.isNotBlank() }
            albums.add(id ?: album.lowercase(), RecapEntry(id, album, song.thumbnails, plays, seconds))
        }
    }
    return Recap(
        plays = music.sumOf { it.plays },
        minutes = music.sumOf { it.seconds } / 60,
        days = days,
        longestStreak = longestStreak(days),
        songCount = music.size,
        songs = music.take(TOP_SONGS).map { RecapSong(it.song, it.plays, it.seconds / 60) },
        artists = artists.top(),
        albums = albums.top(),
    )
}

private fun MutableMap<String, RecapEntry>.add(
    key: String,
    entry: RecapEntry,
) {
    val known = this[key]
    this[key] = known?.copy(plays = known.plays + entry.plays, seconds = known.seconds + entry.seconds) ?: entry
}

fun longestStreak(days: List<Long>): Int {
    var best = 0
    var run = 0
    var last: Long? = null
    days.distinct().sorted().forEach { day ->
        run = if (last == day - 1) run + 1 else 1
        last = day
        best = maxOf(best, run)
    }
    return best
}

private fun Map<String, RecapEntry>.top() = values.sortedByDescending { it.plays }.take(TOP_ENTRIES)
