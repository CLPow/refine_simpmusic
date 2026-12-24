package com.maxrave.simpmusic.ui.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Shader
import android.os.PowerManager
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.sp
import androidx.glance.appwidget.updateAll
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.toBitmap
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.viewModel.SharedViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.atomic.AtomicBoolean

object WidgetUpdater : KoinComponent {
    private val started = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val sharedViewModel by inject<SharedViewModel>()

    private data class PlaybackSignature(
        val videoId: String?,
        val title: String,
        val artist: String,
        val thumbnail: String?,
        val isPlaying: Boolean,
        val isLiked: Boolean,
        val lines: Int,
    )

    @OptIn(FlowPreview::class)
    fun ensureStarted(context: Context) {
        if (!started.compareAndSet(false, true)) return
        val appContext = context.applicationContext
        scope.launch {
            combine(
                sharedViewModel.nowPlayingScreenData,
                sharedViewModel.controllerState,
                WidgetState.player.nowPlaying,
            ) { screen, controller, item ->
                PlaybackSignature(
                    videoId = item?.mediaId,
                    title = screen.nowPlayingTitle,
                    artist = screen.artistName,
                    thumbnail = screen.thumbnailURL,
                    isPlaying = controller.isPlaying,
                    isLiked = controller.isLiked,
                    lines = screen.lyricsData?.lyrics?.lines?.size ?: 0,
                )
            }.distinctUntilChanged()
                .debounce(UPDATE_DEBOUNCE_MS)
                .collectLatest { signature ->
                    val turning = WidgetState.turningTo?.videoId
                    if (turning != null && turning != signature.videoId) delay(TURN_TIMEOUT_MS)
                    WidgetState.turningTo = null
                    updateAll(appContext)
                    if (signature.isPlaying) followWords(appContext)
                }
        }
    }

    fun refresh(context: Context) {
        val appContext = context.applicationContext
        ensureStarted(appContext)
        scope.launch { updateAll(appContext) }
    }

    private suspend fun updateAll(context: Context) {
        attempt("classic") { TurntableWidget().updateAll(context) }
        attempt("words") { WordsWidget.show(context) }
        attempt("crossroads") {
            if (CrossroadsWidget.ids(context).isEmpty()) return@attempt
            CrossroadsWidget.show(context)
            val seed = WidgetState.song()?.videoId ?: return@attempt
            if (WidgetState.knownRoads(seed) == null) {
                delay(ROADS_DELAY_MS)
                WidgetState.loadRoads(seed)
                CrossroadsWidget.show(context)
            }
        }
    }

    private suspend fun followWords(context: Context) {
        if (WordsWidget.ids(context).isEmpty()) return
        val lines = WordsWidget.lines()
        if (lines.isEmpty()) return
        val power = context.getSystemService(PowerManager::class.java)
        while (currentCoroutineContext().isActive) {
            delay(WORDS_TICK_MS)
            if (!power.isInteractive) continue
            val line = lines.lineAt(WidgetState.position())
            if (line >= 0 && line != WordsWidget.shownLine) attempt("words") { WordsWidget.showLine(context, line) }
        }
    }

    private suspend fun attempt(
        widget: String,
        block: suspend () -> Unit,
    ) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.w("WidgetUpdater", "$widget widget update failed: ${e.message}")
        }
    }

    private const val UPDATE_DEBOUNCE_MS = 400L
    private const val TURN_TIMEOUT_MS = 8_000L
    private const val ROADS_DELAY_MS = 1_200L
    private const val WORDS_TICK_MS = 200L
}

internal object WidgetStyle {
    private val Base = Color(0xFF121212)

    fun surfaceFor(palette: Color): Color = lerp(palette, Base, 0.62f)

    val OnSurface = Color.White
    val OnSurfaceMuted = Color.White.copy(alpha = 0.7f)

    val TitleSize = 15.sp
    val BodySize = 12.sp
    val LabelSize = 11.sp
}

internal suspend fun Context.loadWidgetArtwork(
    url: String?,
    px: Int = WIDGET_ART_PX,
    circle: Boolean = false,
): Bitmap? {
    if (url.isNullOrBlank()) return null
    return WidgetArtCache.get(this, url, px, circle)
}

private object WidgetArtCache {
    private const val MAX_ENTRIES = 24
    private val mutex = Mutex()
    private val entries = LinkedHashMap<String, Bitmap>(MAX_ENTRIES, 0.75f, true)

    suspend fun get(
        context: Context,
        url: String,
        px: Int,
        circle: Boolean,
    ): Bitmap? =
        mutex.withLock {
            val key = "$px@$url"
            val circleKey = "circle@$key"
            if (circle) entries[circleKey]?.let { return@withLock it }
            val square =
                entries[key]
                    ?: (runCatching { context.decodeWidgetArtwork(url, px) }.getOrNull() ?: return@withLock null)
                        .also { entries[key] = it }
            val bitmap = if (circle) square.toCircle().also { entries[circleKey] = it } else square
            while (entries.size > MAX_ENTRIES) entries.remove(entries.keys.first())
            bitmap
        }
}

private fun Bitmap.toCircle(): Bitmap {
    val side = minOf(width, height)
    val out = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    val shader =
        BitmapShader(this, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(Matrix().apply { setTranslate(-(width - side) / 2f, -(height - side) / 2f) })
        }
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
    Canvas(out).drawCircle(side / 2f, side / 2f, side / 2f, paint)
    return out
}

private suspend fun Context.decodeWidgetArtwork(
    url: String,
    px: Int,
): Bitmap? {
    val request =
        ImageRequest
            .Builder(this)
            .data(url)
            .diskCachePolicy(CachePolicy.ENABLED)
            .diskCacheKey(url + "BIGGER")
            .allowHardware(false)
            .size(px, px)
            .build()
    return (SingletonImageLoader.get(this).execute(request) as? SuccessResult)?.image?.toBitmap()
}

private const val WIDGET_ART_PX = 240
