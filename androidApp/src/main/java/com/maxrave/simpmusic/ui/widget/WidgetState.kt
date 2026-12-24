package com.maxrave.simpmusic.ui.widget

import android.content.Context
import android.graphics.Bitmap
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.data.model.metadata.Lyrics
import com.maxrave.domain.data.model.streams.YouTubeWatchEndpoint
import com.maxrave.domain.mediaservice.handler.MediaPlayerHandler
import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.utils.toRoads
import com.maxrave.domain.utils.toTrack
import com.maxrave.simpmusic.R
import com.maxrave.simpmusic.viewModel.SharedViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

internal class WidgetSong(
    val videoId: String,
    val title: String,
    val artist: String,
    val thumbnail: String?,
)

internal class Road(
    val label: String,
    val track: Track,
    val tracks: List<Track>,
    val playlistId: String?,
    val playlistName: String?,
    val continuation: String?,
    val fallbackLabel: Int = R.string.widget_up_next,
)

internal class WidgetLine(
    val startMs: Long,
    val text: String,
)

internal val Track.widgetThumbnail: String? get() = thumbnails?.maxByOrNull { it.width }?.url

internal fun Track.toWidgetSong() = WidgetSong(videoId, title, artists?.joinToString(", ") { it.name }.orEmpty(), widgetThumbnail)

internal fun Lyrics?.timedLines(): List<WidgetLine> =
    this
        ?.takeIf { !it.error && it.syncType != null && it.syncType != "UNSYNCED" }
        ?.lines
        .orEmpty()
        .mapNotNull { line ->
            val start = line.startTimeMs.toLongOrNull() ?: return@mapNotNull null
            line.words.takeIf { it.isNotBlank() }?.let { WidgetLine(start, it) }
        }.takeIf { lines -> lines.size > 1 && lines.any { it.startMs > 0 } }
        .orEmpty()

internal fun List<WidgetLine>.lineAt(positionMs: Long): Int = indexOfLast { it.startMs <= positionMs }

internal object WidgetState : KoinComponent {
    val sharedViewModel by inject<SharedViewModel>()
    val player by inject<MediaPlayerHandler>()
    private val songRepository by inject<SongRepository>()

    private const val KEPT_SONGS = 8
    private const val SPARE_SONGS = 12
    private val roadsBySong =
        object : LinkedHashMap<String, List<Road?>>(KEPT_SONGS, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<Road?>>) = size > KEPT_SONGS
        }

    private val loading = Mutex()

    @Volatile
    var turningTo: Track? = null

    suspend fun song(): WidgetSong? {
        turningTo?.let { return it.toWidgetSong() }
        val screen = sharedViewModel.nowPlayingScreenData.value
        val id = player.nowPlaying.value?.mediaId
        if (id != null && screen.nowPlayingTitle.isNotBlank()) return WidgetSong(id, screen.nowPlayingTitle, screen.artistName, screen.thumbnailURL)
        return runCatching { songRepository.getRecentSong(1, 0).firstOrNull() }.getOrNull()?.toTrack()?.toWidgetSong()
    }

    fun knownRoads(videoId: String?): List<Road?>? = synchronized(roadsBySong) { videoId?.let { roadsBySong[it] } }

    suspend fun loadRoads(videoId: String): List<Road?> = loading.withLock { knownRoads(videoId) ?: fetchRoads(videoId) }

    private suspend fun fetchRoads(videoId: String): List<Road?> {
        val chips = songRepository.getRadioChips(videoId, "RDAMVM$videoId").toRoads().all
        val radios =
            coroutineScope {
                chips
                    .map { chip ->
                        async {
                            chip?.let {
                                songRepository
                                    .getRadioFromEndpoint(YouTubeWatchEndpoint(videoId = videoId, playlistId = it.playlistId, params = it.params))
                                    .firstOrNull()
                                    ?.data
                            }
                        }
                    }.awaitAll()
            }
        val used = mutableSetOf(videoId)
        val roads =
            chips.mapIndexed { index, chip ->
                val (tracks, continuation) = radios[index] ?: return@mapIndexed null
                val start = tracks.indexOfFirst { it.videoId !in used }
                if (chip == null || start < 0) return@mapIndexed null
                used += tracks[start].videoId
                Road(chip.title, tracks[start], tracks.drop(start), chip.playlistId, chip.title, continuation)
            }
        val filled = fillFromQueue(videoId, roads, used)
        if (filled.any { it != null }) synchronized(roadsBySong) { roadsBySong[videoId] = filled }
        return filled
    }

    private suspend fun fillFromQueue(
        videoId: String,
        roads: List<Road?>,
        used: MutableSet<String>,
    ): List<Road?> {
        if (roads.none { it == null }) return roads
        val data = player.queueData.value?.data
        val queue = data?.listTracks.orEmpty()
        val current = song()?.title
        val spare =
            spareRoads(R.string.widget_up_next, queue.drop(queue.indexOfFirst { it.videoId == videoId } + 1), data)
                .ifEmpty { spareRoads(R.string.widget_up_next, related(videoId), null) }
                .plus(spareRoads(R.string.widget_play_again, recent(), null))
                .filter { it.track.videoId !in used && !it.track.title.equals(current, ignoreCase = true) }
                .distinctBy { it.track.videoId }
                .iterator()
        return roads.map { road -> road ?: if (spare.hasNext()) spare.next() else null }
    }

    private fun spareRoads(
        label: Int,
        tracks: List<Track>,
        from: QueueData.Data?,
    ): List<Road> =
        tracks.take(SPARE_SONGS).mapIndexed { index, track ->
            Road(
                label = "",
                fallbackLabel = label,
                track = track,
                tracks = tracks.drop(index),
                playlistId = from?.playlistId ?: "RDAMVM${track.videoId}",
                playlistName = from?.playlistName,
                continuation = from?.continuation,
            )
        }

    private suspend fun recent(): List<Track> =
        runCatching { songRepository.getRecentSong(SPARE_SONGS, 0).map { it.toTrack() } }.getOrDefault(emptyList())

    private suspend fun related(videoId: String): List<Track> =
        songRepository
            .getRadioFromEndpoint(YouTubeWatchEndpoint(videoId = videoId, playlistId = "RDAMVM$videoId"))
            .firstOrNull()
            ?.data
            ?.first
            .orEmpty()

    suspend fun position(): Long = withContext(Dispatchers.Main) { player.getProgress() }

    suspend fun art(
        context: Context,
        url: String?,
    ): Bitmap? = context.loadWidgetArtwork(url)
}
