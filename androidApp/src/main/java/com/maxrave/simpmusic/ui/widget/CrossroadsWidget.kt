package com.maxrave.simpmusic.ui.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import com.maxrave.simpmusic.R
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class CrossroadsWidgetReceiver : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray,
    ) = redraw(context)

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        id: Int,
        options: Bundle,
    ) = redraw(context)

    private fun redraw(context: Context) {
        CrossroadsWidget.shownSong = null
        WidgetUpdater.refresh(context)
    }
}

internal object CrossroadsWidget {
    private val mutex = Mutex()
    private var side = 0

    @Volatile
    var shownSong: String? = null

    private val ROADS = intArrayOf(R.id.road_0, R.id.road_1, R.id.road_2, R.id.road_3)
    private val ARTS = intArrayOf(R.id.road_0_art, R.id.road_1_art, R.id.road_2_art, R.id.road_3_art)
    private val LABELS = intArrayOf(R.id.road_0_label, R.id.road_1_label, R.id.road_2_label, R.id.road_3_label)
    private val TITLES = intArrayOf(R.id.road_0_title, R.id.road_1_title, R.id.road_2_title, R.id.road_3_title)
    private val PAGES = intArrayOf(R.id.mid_0, R.id.mid_1)
    private val PAGE_ARTS = intArrayOf(R.id.mid_0_art, R.id.mid_1_art)
    private val PAGE_TITLES = intArrayOf(R.id.mid_0_title, R.id.mid_1_title)
    private val PAGE_ARTISTS = intArrayOf(R.id.mid_0_artist, R.id.mid_1_artist)
    private val PAGE_PLAYS = intArrayOf(R.id.mid_0_play, R.id.mid_1_play)
    private val PAGE_LIKES = intArrayOf(R.id.mid_0_like, R.id.mid_1_like)

    fun ids(context: Context): IntArray =
        AppWidgetManager.getInstance(context).getAppWidgetIds(ComponentName(context, CrossroadsWidgetReceiver::class.java))

    suspend fun show(
        context: Context,
        turned: Boolean = false,
    ) = mutex.withLock {
        val ids = ids(context)
        if (ids.isEmpty()) return@withLock
        val song = WidgetState.song()
        val roads = WidgetState.knownRoads(song?.videoId)
        val controller = WidgetState.sharedViewModel.controllerState.value
        val playing = turned || WidgetState.turningTo != null || controller.isPlaying
        val art = WidgetState.art(context, song?.thumbnail)
        val entering = shownSong == null || song?.videoId != shownSong
        if (entering) {
            shownSong = song?.videoId
            side = 1 - side
        }
        val roadArts = List(ROADS.size) { WidgetState.art(context, roads?.getOrNull(it)?.track?.widgetThumbnail) }
        val manager = AppWidgetManager.getInstance(context)
        ids.forEach { id ->
            val options = manager.getAppWidgetOptions(id)
            val views = RemoteViews(context.packageName, layoutFor(options))
            val tiny = options.narrow && options.short
            (if (entering) listOf(side) else PAGES.indices.toList()).forEach { page ->
                views.setImageViewBitmap(PAGE_ARTS[page], art)
                views.setTextViewText(PAGE_TITLES[page], song?.title ?: context.getString(R.string.app_name))
                views.setTextViewText(PAGE_ARTISTS[page], song?.artist ?: context.getString(R.string.widget_tap_to_play))
                views.setImageViewResource(PAGE_PLAYS[page], if (playing) R.drawable.rounded_pause_24 else R.drawable.rounded_play_arrow_24)
                views.setContentDescription(PAGE_PLAYS[page], context.getString(if (playing) R.string.widget_pause else R.string.widget_play))
                val liked = controller.isLiked && WidgetState.turningTo == null
                views.setImageViewResource(PAGE_LIKES[page], if (liked) R.drawable.widget_thumb_up_filled_24 else R.drawable.widget_thumb_up_24)
                views.setContentDescription(PAGE_LIKES[page], context.getString(if (liked) R.string.widget_liked else R.string.widget_like))
                views.setOnClickPendingIntent(PAGES[page], WidgetActionReceiver.tap(context, WidgetActionReceiver.PLAY_PAUSE))
                views.setOnClickPendingIntent(PAGE_LIKES[page], WidgetActionReceiver.tap(context, WidgetActionReceiver.LIKE))
                views.setOnClickPendingIntent(PAGE_TITLES[page], WidgetActionReceiver.openApp(context))
            }
            if (entering) views.setDisplayedChild(R.id.mid, side)
            ROADS.indices.forEach { index ->
                val road = roads?.getOrNull(index)
                views.setViewVisibility(ROADS[index], if (tiny) View.GONE else View.VISIBLE)
                views.setImageViewBitmap(ARTS[index], roadArts[index])
                views.setTextViewText(LABELS[index], road?.let { it.label.ifEmpty { context.getString(road.fallbackLabel) } }.orEmpty())
                views.setTextViewText(TITLES[index], road?.track?.title.orEmpty())
                views.setViewVisibility(TITLES[index], if (road == null) View.GONE else View.VISIBLE)
                if (road != null && song != null) {
                    views.setOnClickPendingIntent(ROADS[index], WidgetActionReceiver.tap(context, WidgetActionReceiver.ROAD, index, song.videoId))
                }
            }
            manager.updateAppWidget(id, views)
        }
    }

    private val Bundle.narrow get() = getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 300) < 230
    private val Bundle.short get() = getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 180) < 130

    private fun layoutFor(options: Bundle): Int =
        when {
            options.short -> R.layout.widget_crossroads_row
            options.narrow -> R.layout.widget_crossroads_square
            else -> R.layout.widget_crossroads
        }
}
