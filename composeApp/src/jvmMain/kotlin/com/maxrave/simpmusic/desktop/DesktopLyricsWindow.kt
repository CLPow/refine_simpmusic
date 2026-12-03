package com.maxrave.simpmusic.desktop

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.window.WindowDraggableArea
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.onPointerEvent
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.window.Window
import com.maxrave.domain.lyrics.stripRichSyncTimestamps
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.simpmusic.lyrics.activeLyricIndex
import com.maxrave.simpmusic.lyrics.lyricTimings
import com.maxrave.simpmusic.lyrics.nextLyricIndex
import androidx.compose.runtime.produceState
import com.maxrave.simpmusic.ui.icon.Close
import com.maxrave.simpmusic.ui.icon.Pause
import com.maxrave.simpmusic.ui.icon.PlayArrow
import com.maxrave.simpmusic.ui.icon.PushPin
import com.maxrave.simpmusic.ui.icon.SimpIcons
import com.maxrave.simpmusic.ui.icon.SkipNext
import com.maxrave.simpmusic.ui.icon.SkipPrevious
import com.maxrave.simpmusic.ui.theme.fontFamily
import com.maxrave.simpmusic.viewModel.SharedViewModel
import com.maxrave.simpmusic.viewModel.UIEvent
import com.sun.jna.CallbackReference
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.awt.GraphicsEnvironment
import java.awt.Point
import java.awt.Rectangle
import java.awt.Toolkit
import java.awt.event.ComponentAdapter
import java.awt.event.ComponentEvent

private const val LYRICS_WIDTH = 960
private const val LYRICS_HEIGHT = 150
private const val BOTTOM_MARGIN = 48

@OptIn(ExperimentalComposeUiApi::class, FlowPreview::class)
@Composable
fun DesktopLyricsWindow(
    sharedViewModel: SharedViewModel,
    dataStore: DataStoreManager,
) {
    val enabled by dataStore.getString(DesktopSettings.DESKTOP_LYRICS).collectAsState(null)
    if (enabled != DataStoreManager.TRUE) return
    val locked by dataStore.getString(DesktopSettings.DESKTOP_LYRICS_LOCKED).collectAsState(null)
    val isLocked = locked == DataStoreManager.TRUE
    val scope = rememberCoroutineScope()
    val loadedPosition by produceState<Point?>(null) {
        value = restorePosition(dataStore.getString(DesktopSettings.DESKTOP_LYRICS_POSITION).first())
    }
    val startPosition = loadedPosition ?: return
    val moves = remember { MutableStateFlow(startPosition) }
    LaunchedEffect(Unit) {
        moves.debounce(400).collect { p ->
            dataStore.putString(DesktopSettings.DESKTOP_LYRICS_POSITION, "${p.x},${p.y}")
        }
    }

    Window(
        create = {
            ComposeWindow().apply {
                type = java.awt.Window.Type.UTILITY
                isUndecorated = true
                isTransparent = true
                focusableWindowState = false
                isResizable = false
                title = "Lyrics"
                setSize(LYRICS_WIDTH, LYRICS_HEIGHT)
                location = startPosition
                addComponentListener(
                    object : ComponentAdapter() {
                        override fun componentMoved(e: ComponentEvent) {
                            moves.value = location
                        }
                    },
                )
            }
        },
        dispose = {
            it.dispose()
            desktopWndProc = null
            previousDesktopWndProc = null
        },
    ) {
        LaunchedEffect(Unit) { pinToDesktop(window) }
        LaunchedEffect(isLocked) { setClickThrough(window, isLocked) }
        var hovered by remember { mutableStateOf(false) }
        val showChrome = hovered && !isLocked
        Box(
            Modifier
                .fillMaxSize()
                .onPointerEvent(PointerEventType.Enter) { hovered = true }
                .onPointerEvent(PointerEventType.Exit) { hovered = false },
        ) {
            WindowDraggableArea(Modifier.fillMaxSize()) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (showChrome) Color.Black.copy(alpha = 0.45f) else Color.Transparent)
                        .padding(horizontal = 24.dp, vertical = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LyricsLines(sharedViewModel)
                }
            }
            if (showChrome) {
                val controller by sharedViewModel.controllerState.collectAsState()
                Row(
                    Modifier.align(Alignment.TopEnd).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ChromeButton(SimpIcons.SkipPrevious) { sharedViewModel.onUIEvent(UIEvent.Previous) }
                    ChromeButton(if (controller.isPlaying) SimpIcons.Pause else SimpIcons.PlayArrow) {
                        sharedViewModel.onUIEvent(UIEvent.PlayPause)
                    }
                    ChromeButton(SimpIcons.SkipNext) { sharedViewModel.onUIEvent(UIEvent.Next) }
                    ChromeButton(SimpIcons.PushPin) {
                        hovered = false
                        scope.launch { dataStore.putString(DesktopSettings.DESKTOP_LYRICS_LOCKED, DataStoreManager.TRUE) }
                    }
                    ChromeButton(SimpIcons.Close) {
                        scope.launch { dataStore.putString(DesktopSettings.DESKTOP_LYRICS, DataStoreManager.FALSE) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LyricsLines(sharedViewModel: SharedViewModel) {
    val data by sharedViewModel.nowPlayingScreenData.collectAsState()
    val timeline = sharedViewModel.timeline.collectAsState()
    val lyrics = data.lyricsData?.lyrics
    val lines = lyrics?.lines.orEmpty()
    val synced = lines.isNotEmpty() && lyrics?.syncType != null && lyrics.syncType != "UNSYNCED"
    val timings = remember(lines) { lyricTimings(lines) }
    val shown by remember(timings, synced) {
        derivedStateOf {
            val now = timeline.value.current
            if (!synced || timings.isEmpty() || now <= 0 || now < timings.first().startMs) {
                null
            } else {
                activeLyricIndex(timings, now) to nextLyricIndex(timings, now)
            }
        }
    }
    val title = data.nowPlayingTitle
    if (title.isBlank()) return
    val (current, next) =
        when (val position = shown) {
            null -> title to data.artistName
            else -> {
                val (active, upcoming) = position
                if (active >= 0) {
                    lines[active].words.display() to lines.getOrNull(active + 1)?.words?.display().orEmpty()
                } else {
                    "♪" to lines.getOrNull(upcoming)?.words?.display().orEmpty()
                }
            }
        }
    val family = fontFamily()
    val shadow = Shadow(Color.Black.copy(alpha = 0.9f), Offset(0f, 2f), blurRadius = 8f)
    AnimatedContent(
        targetState = current to next,
        transitionSpec = {
            (fadeIn() + slideInVertically { it / 4 }) togetherWith (fadeOut() + slideOutVertically { -it / 4 })
        },
        label = "desktopLyric",
    ) { (line, upcoming) ->
        Column(
            Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            BasicText(
                text = line,
                style =
                    TextStyle(
                        color = Color.White,
                        fontFamily = family,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                        shadow = shadow,
                    ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                autoSize = TextAutoSize.StepBased(minFontSize = 20.sp, maxFontSize = 38.sp),
            )
            if (upcoming.isNotBlank()) {
                BasicText(
                    text = upcoming,
                    style =
                        TextStyle(
                            color = Color.White.copy(alpha = 0.7f),
                            fontFamily = family,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 20.sp,
                            textAlign = TextAlign.Center,
                            shadow = shadow,
                        ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        }
    }
}

private fun String.display(): String = stripRichSyncTimestamps(this).trim().ifEmpty { "♪" }

@Composable
private fun ChromeButton(
    icon: ImageVector,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
    }
}

private fun restorePosition(saved: String?): Point {
    val point =
        saved
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.takeIf { it.size == 2 }
            ?.let { Point(it[0], it[1]) }
    val screens = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices.map { it.defaultConfiguration.bounds }
    if (point != null && screens.any { it.intersects(Rectangle(point.x, point.y, LYRICS_WIDTH, LYRICS_HEIGHT)) }) return point
    val config = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
    val insets = Toolkit.getDefaultToolkit().getScreenInsets(config)
    val bounds = config.bounds
    val workBottom = bounds.y + bounds.height - insets.bottom
    return Point(bounds.x + (bounds.width - LYRICS_WIDTH) / 2, workBottom - LYRICS_HEIGHT - BOTTOM_MARGIN)
}

private const val GWL_EXSTYLE = -20
private const val WS_EX_TRANSPARENT = 0x20
private const val WS_EX_LAYERED = 0x80000
private const val WS_EX_NOACTIVATE = 0x08000000

private fun setClickThrough(
    window: ComposeWindow,
    enabled: Boolean,
) {
    if (!WindowsIntegration.isWindows) return
    runCatching {
        val hwnd = WinDef.HWND(Pointer(window.windowHandle))
        val style = User32.INSTANCE.GetWindowLong(hwnd, GWL_EXSTYLE) or WS_EX_NOACTIVATE
        val next = if (enabled) style or WS_EX_TRANSPARENT or WS_EX_LAYERED else style and WS_EX_TRANSPARENT.inv()
        User32.INSTANCE.SetWindowLong(hwnd, GWL_EXSTYLE, next)
    }
}

private const val GWLP_WNDPROC = -4
private const val WM_WINDOWPOSCHANGING = 0x0046
private const val SWP_NOSIZE = 0x0001
private const val SWP_NOMOVE = 0x0002
private const val SWP_NOZORDER = 0x0004
private const val SWP_NOACTIVATE = 0x0010
private val HWND_BOTTOM = WinDef.HWND(Pointer(1))

private var desktopWndProc: WinUser.WindowProc? = null
private var previousDesktopWndProc: Pointer? = null

private fun pinToDesktop(window: ComposeWindow) {
    if (!WindowsIntegration.isWindows) return
    runCatching {
        val hwnd = WinDef.HWND(Pointer(window.windowHandle))
        if (desktopWndProc == null) {
            val proc =
                WinUser.WindowProc { h, msg, wParam, lParam ->
                    if (msg == WM_WINDOWPOSCHANGING && lParam.toLong() != 0L) {
                        val pos = Pointer(lParam.toLong())
                        val flagsOffset = 2L * Native.POINTER_SIZE + 16
                        pos.setPointer(Native.POINTER_SIZE.toLong(), HWND_BOTTOM.pointer)
                        pos.setInt(flagsOffset, pos.getInt(flagsOffset) and SWP_NOZORDER.inv())
                    }
                    val previous = previousDesktopWndProc
                    if (previous == null) {
                        User32.INSTANCE.DefWindowProc(h, msg, wParam, lParam)
                    } else {
                        User32.INSTANCE.CallWindowProc(previous, h, msg, wParam, lParam)
                    }
                }
            desktopWndProc = proc
            previousDesktopWndProc = User32.INSTANCE.SetWindowLongPtr(hwnd, GWLP_WNDPROC, CallbackReference.getFunctionPointer(proc))
        }
        User32.INSTANCE.SetWindowPos(hwnd, HWND_BOTTOM, 0, 0, 0, 0, SWP_NOMOVE or SWP_NOSIZE or SWP_NOACTIVATE)
    }
}
