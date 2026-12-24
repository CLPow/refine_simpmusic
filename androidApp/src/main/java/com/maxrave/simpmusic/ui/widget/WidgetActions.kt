package com.maxrave.simpmusic.ui.widget

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.maxrave.common.Config
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.mediaservice.handler.MediaPlayerHandler
import com.maxrave.domain.mediaservice.handler.PlayerEvent
import com.maxrave.domain.mediaservice.handler.PlaylistType
import com.maxrave.domain.mediaservice.handler.QueueData
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.MainActivity
import com.maxrave.simpmusic.viewModel.UIEvent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import org.koin.core.qualifier.named

class WidgetActionReceiver :
    BroadcastReceiver(),
    KoinComponent {
    private val localPlayer by inject<MediaPlayerHandler>(named(Config.LOCAL_PLAYER))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val app = context.applicationContext
        val pending = goAsync()
        scope.launch {
            try {
                when (intent.action) {
                    PLAY_PAUSE -> playPause()
                    LIKE -> if (loaded) WidgetState.sharedViewModel.onUIEvent(UIEvent.ToggleLike)
                    ROAD -> turn(app, intent.getStringExtra(EXTRA_SEED), intent.getIntExtra(EXTRA_INDEX, -1))
                    LINE -> jump(app, intent)
                }
            } catch (e: Exception) {
                Logger.w("WidgetAction", "${intent.action} failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    private val loaded get() = WidgetState.player.nowPlayingState.value.isNotEmpty()

    private suspend fun playPause() {
        if (loaded) WidgetState.sharedViewModel.onUIEvent(UIEvent.PlayPause) else localPlayer.restoreQueueAndPlay()
    }

    private suspend fun turn(
        context: Context,
        seed: String?,
        index: Int,
    ) {
        val road = WidgetState.loadRoads(seed ?: return).getOrNull(index) ?: return
        WidgetState.turningTo = road.track
        CrossroadsWidget.show(context, turned = true)
        play(road.track, road)
        WidgetState.loadRoads(road.track.videoId)
        CrossroadsWidget.show(context)
    }

    private fun play(
        track: Track,
        road: Road,
    ) {
        WidgetState.player.setQueueData(
            QueueData.Data(
                listTracks = road.tracks,
                firstPlayedTrack = track,
                playlistId = road.playlistId,
                playlistName = road.playlistName,
                playlistType = PlaylistType.RADIO,
                continuation = road.continuation,
            ),
        )
        WidgetState.sharedViewModel.loadMediaItemFromTrack(track, Config.PLAYLIST_CLICK, 0)
    }

    private suspend fun jump(
        context: Context,
        intent: Intent,
    ) {
        if (!loaded) {
            localPlayer.restoreQueueAndPlay()
            return
        }
        if (intent.getStringExtra(EXTRA_SEED) != WidgetState.player.nowPlaying.value?.mediaId) return
        val index = intent.getIntExtra(EXTRA_INDEX, -1)
        val playing = WidgetState.sharedViewModel.controllerState.value.isPlaying
        if (index == WordsWidget.shownLine && playing) {
            WidgetState.sharedViewModel.onUIEvent(UIEvent.PlayPause)
            return
        }
        val duration = WidgetState.player.getPlayerDuration()
        val start = intent.getLongExtra(EXTRA_START, -1L)
        if (duration <= 0L || start < 0L) return
        WordsWidget.showLine(context, index)
        WidgetState.player.onPlayerEvent(PlayerEvent.UpdateProgress(start * 100f / duration))
        if (!playing) WidgetState.sharedViewModel.onUIEvent(UIEvent.PlayPause)
    }

    companion object {
        const val PLAY_PAUSE = "com.maxrave.simpmusic.widget.PLAY_PAUSE"
        const val LIKE = "com.maxrave.simpmusic.widget.LIKE"
        const val ROAD = "com.maxrave.simpmusic.widget.ROAD"
        const val LINE = "com.maxrave.simpmusic.widget.LINE"
        const val EXTRA_SEED = "seed"
        const val EXTRA_INDEX = "index"
        const val EXTRA_START = "start"

        fun tap(
            context: Context,
            action: String,
            index: Int = 0,
            seed: String? = null,
        ): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                action.hashCode() + index,
                Intent(context, WidgetActionReceiver::class.java).setAction(action).putExtra(EXTRA_INDEX, index).putExtra(EXTRA_SEED, seed),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        fun lineTemplate(context: Context): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                LINE.hashCode(),
                Intent(context, WidgetActionReceiver::class.java).setAction(LINE),
                PendingIntent.FLAG_UPDATE_CURRENT or if (android.os.Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0,
            )

        fun openApp(context: Context): PendingIntent =
            PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}
