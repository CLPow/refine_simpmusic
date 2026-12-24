package com.maxrave.simpmusic.ui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.view.View
import android.widget.RemoteViews
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.graphics.get
import androidx.core.graphics.scale
import androidx.core.widget.RemoteViewsCompat
import com.maxrave.simpmusic.R
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class WordsWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = WidgetUpdater.refresh(context)
}

internal object WordsWidget {
    private const val AHEAD = 2
    private val mutex = Mutex()

    @Volatile
    var shownLine = -1
        private set

    fun ids(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, WordsWidgetReceiver::class.java))

    fun lines(): List<WidgetLine> =
        WidgetState.sharedViewModel.nowPlayingScreenData.value.lyricsData
            ?.lyrics
            .timedLines()

    suspend fun show(context: Context) =
        mutex.withLock {
            val ids = ids(context)
            if (ids.isEmpty()) return@withLock
            val song = WidgetState.song()
            val lines = lines()
            val playing = WidgetState.sharedViewModel.controllerState.value.isPlaying
            val art = WidgetState.art(context, song?.thumbnail)
            shownLine = lines.lineAt(WidgetState.position())
            val views = RemoteViews(context.packageName, R.layout.widget_words)
            views.setImageViewBitmap(R.id.words_art, art)
            views.setInt(R.id.words_background, "setColorFilter", WidgetStyle.surfaceFor(art.averageColor()).toArgb())
            views.setTextViewText(R.id.words_title, song?.title ?: context.getString(R.string.app_name))
            views.setTextViewText(R.id.words_artist, song?.artist ?: context.getString(R.string.widget_tap_to_play))
            views.setImageViewResource(R.id.words_play, if (playing) R.drawable.rounded_pause_24 else R.drawable.rounded_play_arrow_24)
            views.setContentDescription(R.id.words_play, context.getString(if (playing) R.string.widget_pause else R.string.widget_play))
            views.setOnClickPendingIntent(R.id.words_play, WidgetActionReceiver.tap(context, WidgetActionReceiver.PLAY_PAUSE))
            views.setOnClickPendingIntent(R.id.words_song, WidgetActionReceiver.openApp(context))
            views.setPendingIntentTemplate(R.id.words_list, WidgetActionReceiver.lineTemplate(context))
            views.setViewVisibility(R.id.words_list, if (lines.isEmpty()) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.words_empty, if (lines.isEmpty()) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.words_empty, context.getString(if (playing) R.string.widget_words_none else R.string.widget_words_idle))
            val manager = AppWidgetManager.getInstance(context)
            ids.forEach { id ->
                if (lines.isNotEmpty()) fill(context, views, id, song?.videoId, lines, shownLine)
                manager.updateAppWidget(id, views)
            }
        }

    suspend fun showLine(
        context: Context,
        index: Int,
    ) = mutex.withLock {
        val lines = lines()
        if (lines.isEmpty()) return@withLock
        val back = index < shownLine
        shownLine = index
        val manager = AppWidgetManager.getInstance(context)
        val videoId = WidgetState.player.nowPlaying.value?.mediaId
        ids(context).forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_words)
            fill(context, views, id, videoId, lines, index)
            views.setScrollPosition(R.id.words_list, (if (back) index - AHEAD else index + AHEAD).coerceIn(0, lines.lastIndex))
            manager.partiallyUpdateAppWidget(id, views)
        }
    }

    private fun fill(
        context: Context,
        views: RemoteViews,
        id: Int,
        videoId: String?,
        lines: List<WidgetLine>,
        current: Int,
    ) {
        val items = RemoteViewsCompat.RemoteCollectionItems.Builder().setHasStableIds(true).setViewTypeCount(1)
        lines.forEachIndexed { index, line ->
            val row = RemoteViews(context.packageName, R.layout.widget_words_line)
            row.setTextViewText(R.id.words_line, line.text)
            row.setTextColor(R.id.words_line, (if (index == current) Color.White else Color.White.copy(alpha = if (index < current) 0.65f else 0.5f)).toArgb())
            row.setOnClickFillInIntent(
                R.id.words_line,
                Intent()
                    .putExtra(WidgetActionReceiver.EXTRA_INDEX, index)
                    .putExtra(WidgetActionReceiver.EXTRA_START, line.startMs)
                    .putExtra(WidgetActionReceiver.EXTRA_SEED, videoId),
            )
            items.addItem(index.toLong(), row)
        }
        RemoteViewsCompat.setRemoteAdapter(context, views, id, R.id.words_list, items.build())
    }

    private fun Bitmap?.averageColor(): Color = this?.let { Color(it.scale(1, 1)[0, 0]) } ?: Color.DarkGray
}
