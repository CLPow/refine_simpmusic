package com.maxrave.kotlinytmusicscraper.models

import com.maxrave.domain.mediaservice.CounterpartLink
import com.maxrave.domain.mediaservice.CounterpartSegment
import com.maxrave.domain.utils.MusicVideoType
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

@Serializable
data class PlaylistPanelRenderer(
    val title: String?,
    val titleText: Runs?,
    val shortBylineText: Runs?,
    val contents: List<Content>,
    val currentIndex: Int?,
    val isInfinite: Boolean? = null,
    val numItemsToShow: Int?,
    val playlistId: String? = null,
    val continuations: List<Continuation>?,
) {
    fun counterpartLinks(): List<CounterpartLink> = contents.mapNotNull { it.counterpartLink }

    fun songIndexOf(index: Int?): Int? {
        if (index == null || contents.getOrNull(index)?.songTrack == null) return null
        return contents.take(index).count { it.songTrack != null }
    }

    @Serializable
    data class Content(
        val playlistPanelVideoWrapperRenderer: PlaylistPanelWrapperVideoRenderer?,
        val playlistPanelVideoRenderer: PlaylistPanelVideoRenderer?,
        val automixPreviewVideoRenderer: AutomixPreviewVideoRenderer?,
    ) {
        val track: PlaylistPanelVideoRenderer?
            get() = playlistPanelVideoRenderer
                ?: playlistPanelVideoWrapperRenderer?.primaryRenderer?.playlistPanelVideoRenderer

        val counterpartTrack: PlaylistPanelVideoRenderer?
            get() = playlistPanelVideoWrapperRenderer
                ?.counterpart
                ?.firstNotNullOfOrNull { it.counterpartRenderer?.playlistPanelVideoRenderer }

        val songTrack: PlaylistPanelVideoRenderer?
            get() = MusicVideoType.preferSong(track, counterpartTrack) { it.musicVideoType }

        val counterpartLink: CounterpartLink?
            get() {
                val wrapper = playlistPanelVideoWrapperRenderer ?: return null
                val primaryId = wrapper.primaryRenderer.playlistPanelVideoRenderer?.videoId ?: return null
                val counterpart = wrapper.counterpart?.firstOrNull { it.counterpartRenderer?.playlistPanelVideoRenderer?.videoId != null } ?: return null
                val counterpartId = counterpart.counterpartRenderer?.playlistPanelVideoRenderer?.videoId ?: return null
                val segments =
                    counterpart.segmentMap?.segment.orEmpty().mapNotNull { segment ->
                        val from = segment.primaryVideoStartTimeMilliseconds?.content?.toLongOrNull() ?: return@mapNotNull null
                        val to = segment.counterpartVideoStartTimeMilliseconds?.content?.toLongOrNull() ?: return@mapNotNull null
                        val duration = segment.durationMilliseconds?.content?.toLongOrNull()?.takeIf { it > 0 } ?: return@mapNotNull null
                        CounterpartSegment(from, to, duration)
                    }
                return CounterpartLink(primaryId, counterpartId, segments)
            }

        @Serializable
        data class PlaylistPanelWrapperVideoRenderer(
            val primaryRenderer: PrimaryRenderer,
            val counterpart: List<Counterpart>? = null,
        ) {
            @Serializable
            data class PrimaryRenderer(
                val playlistPanelVideoRenderer: PlaylistPanelVideoRenderer?,
            )

            @Serializable
            data class Counterpart(
                val counterpartRenderer: CounterpartRenderer?,
                val segmentMap: SegmentMap? = null,
            ) {
                @Serializable
                data class SegmentMap(
                    val segment: List<Segment>? = null,
                ) {
                    @Serializable
                    data class Segment(
                        val primaryVideoStartTimeMilliseconds: JsonPrimitive? = null,
                        val counterpartVideoStartTimeMilliseconds: JsonPrimitive? = null,
                        val durationMilliseconds: JsonPrimitive? = null,
                    )
                }

                @Serializable
                data class CounterpartRenderer(
                    val playlistPanelVideoRenderer: PlaylistPanelVideoRenderer?,
                )
            }
        }
    }
}