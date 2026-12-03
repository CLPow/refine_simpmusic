package com.maxrave.kotlinytmusicscraper.models.response

import com.maxrave.kotlinytmusicscraper.models.ResponseContext
import com.maxrave.kotlinytmusicscraper.models.Thumbnails
import com.maxrave.kotlinytmusicscraper.models.youtube.YouTubeInitialPage
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class PlayerResponse(
    val responseContext: ResponseContext,
    val playabilityStatus: PlayabilityStatus,
    val playerConfig: PlayerConfig?,
    val streamingData: StreamingData?,
    val videoDetails: VideoDetails?,
    @SerialName("playbackTracking")
    val playbackTracking: PlaybackTracking?,
    @SerialName("captions")
    val captions: YouTubeInitialPage.Captions?,
) {
    @Serializable
    data class PlayabilityStatus(
        val status: String,
        val reason: String?,
    )

    @Serializable
    data class PlayerConfig(
        val audioConfig: AudioConfig,
    ) {
        @Serializable
        data class AudioConfig(
            val loudnessDb: Double?,
            val perceptualLoudnessDb: Double?,
        )
    }

    @Serializable
    data class StreamingData(
        val hlsManifestUrl: String?,
        val formats: List<Format>?,
        val adaptiveFormats: List<Format>,
        val expiresInSeconds: Int,
        val serverAbrStreamingUrl: String? = null,
    ) {
        @Serializable
        data class Format(
            val itag: Int,
            val url: String?,
            val mimeType: String,
            val bitrate: Int,
            val width: Int?,
            val height: Int?,
            val contentLength: Long?,
            val quality: String,
            val fps: Int?,
            val qualityLabel: String?,
            val averageBitrate: Int?,
            val audioQuality: String?,
            val approxDurationMs: String?,
            val audioSampleRate: Int?,
            val audioChannels: Int?,
            val loudnessDb: Double?,
            val lastModified: Long?,
            val signatureCipher: String?,
        ) {
            val isAudio: Boolean
                get() = width == null
        }
    }

    @Serializable
    data class VideoDetails(
        val videoId: String,
        val title: String?,
        val author: String?,
        val channelId: String,
        val authorAvatar: String?,
        val authorSubCount: String?,
        val lengthSeconds: String,
        val musicVideoType: String?,
        val viewCount: String?,
        val thumbnail: Thumbnails,
        val description: String?,
    )

    @Serializable
    data class PlaybackTracking(
        @SerialName("videostatsPlaybackUrl")
        val videostatsPlaybackUrl: VideostatsPlaybackUrl?,
        @SerialName("videostatsWatchtimeUrl")
        val videostatsWatchtimeUrl: VideostatsWatchtimeUrl?,
        @SerialName("atrUrl")
        val atrUrl: AtrUrl?,
        @SerialName("videostatsDelayplayUrl")
        val videostatsDelayplayUrl: VideostatsDelayplayUrl? = null,
        @SerialName("videostatsScheduledFlushWalltimeSeconds")
        val videostatsScheduledFlushWalltimeSeconds: List<Int>? = null,
        @SerialName("videostatsDefaultFlushIntervalSeconds")
        val videostatsDefaultFlushIntervalSeconds: Int? = null,
    ) {
        val scheduledFlushSeconds: List<Int>
            get() = videostatsScheduledFlushWalltimeSeconds?.filter { it > 0 }?.takeIf { it.isNotEmpty() } ?: DEFAULT_SCHEDULED_FLUSH_SECONDS

        val defaultFlushIntervalSeconds: Int
            get() = videostatsDefaultFlushIntervalSeconds?.takeIf { it > 0 } ?: DEFAULT_FLUSH_INTERVAL_SECONDS

        @Serializable
        data class VideostatsPlaybackUrl(
            @SerialName("baseUrl")
            val baseUrl: String?,
        )

        @Serializable
        data class VideostatsDelayplayUrl(
            @SerialName("baseUrl")
            val baseUrl: String?,
            @SerialName("elapsedMediaTimeSeconds")
            val elapsedMediaTimeSeconds: Int? = null,
        )

        @Serializable
        data class VideostatsWatchtimeUrl(
            @SerialName("baseUrl")
            val baseUrl: String?,
        )

        @Serializable
        data class AtrUrl(
            @SerialName("baseUrl")
            val baseUrl: String?,
        )

        companion object {
            val DEFAULT_SCHEDULED_FLUSH_SECONDS = listOf(10, 20, 30)
            const val DEFAULT_FLUSH_INTERVAL_SECONDS = 40
        }
    }
}