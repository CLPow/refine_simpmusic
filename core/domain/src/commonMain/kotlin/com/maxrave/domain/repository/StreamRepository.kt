package com.maxrave.domain.repository

import com.maxrave.domain.data.entities.NewFormatEntity
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.data.model.mediaService.SponsorSkipSegments
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.mediaservice.PlayedSegment
import com.maxrave.domain.utils.Resource
import kotlinx.coroutines.flow.Flow

data class PlaybackPingStatus(
    val name: String,
    val code: Int,
    val acceptedAt: Long,
) {
    val accepted: Boolean get() = code in 200..299

    val notSignedIn: Boolean get() = code == CODE_NOT_SIGNED_IN

    val signInExpired: Boolean get() = code == CODE_SIGN_IN_EXPIRED

    companion object {
        const val CODE_NOT_SIGNED_IN = -1
        const val CODE_SIGN_IN_EXPIRED = -2
        val NO_ACCOUNT_CODES = setOf(CODE_NOT_SIGNED_IN, CODE_SIGN_IN_EXPIRED)
    }
}

data class PlaybackTracking(
    val playbackUrl: String,
    val atrUrl: String,
    val watchtimeUrl: String,
    val cpn: String,
    val delayplayUrl: String? = null,
    val delayplayAfterSeconds: Int = 0,
    val scheduledFlushSeconds: List<Int> = listOf(10, 20, 30),
    val defaultFlushIntervalSeconds: Int = 40,
)

data class VideostatsPing(
    val cpn: String,
    val videoId: String,
    val playlistId: String?,
    val mediaTimeMs: Long,
    val wallTimeMs: Long,
    val lengthSeconds: Long? = null,
    val playing: Boolean? = null,
    val segments: List<PlayedSegment> = emptyList(),
    val final: Boolean = false,
    val volume: Int? = null,
    val muted: Boolean? = null,
    val autoplay: Boolean = false,
    val repeatMode: Int? = null,
    val nextFlushWallMs: Long? = null,
    val delaySeconds: Int? = null,
)

interface StreamRepository {
    fun lastPlaybackPingStatus(): PlaybackPingStatus?

    suspend fun insertNewFormat(newFormat: NewFormatEntity)

    fun getNewFormat(videoId: String): Flow<NewFormatEntity?>

    suspend fun getFormatFlow(videoId: String): Flow<NewFormatEntity?>

    suspend fun updateFormat(videoId: String)

    suspend fun getPlaybackTracking(videoId: String): PlaybackTracking?

    fun getStream(
        dataStoreManager: DataStoreManager,
        videoId: String,
        isDownloading: Boolean,
        isVideo: Boolean,
        muxed: Boolean = false,
        audioItag: Int? = null,
    ): Flow<String?>

    suspend fun wantedAudioItag(dataStoreManager: DataStoreManager): Int

    fun deliversQuality(
        storedItag: Int,
        wantedItag: Int,
    ): Boolean

    fun isLowerQuality(
        storedItag: Int,
        wantedItag: Int,
    ): Boolean

    suspend fun sendPlaybackPing(
        tracking: PlaybackTracking,
        ping: VideostatsPing,
    ): Int

    suspend fun sendDelayplayPing(
        tracking: PlaybackTracking,
        ping: VideostatsPing,
    ): Int

    suspend fun sendWatchtimePing(
        tracking: PlaybackTracking,
        ping: VideostatsPing,
    ): Int

    suspend fun sendAtrPing(
        tracking: PlaybackTracking,
        playlistId: String?,
    ): Int

    fun getSkipSegments(videoId: String): Flow<Resource<List<SponsorSkipSegments>>>

    fun getFullMetadata(videoId: String): Flow<Resource<Track>>

    fun is403Url(url: String): Flow<Boolean>

    suspend fun invalidateFormat(videoId: String)

    fun getExtractSource(videoId: String): String?

    fun isPremiumOnly(videoId: String): Boolean

    fun failedOnConnection(videoId: String): Boolean
}