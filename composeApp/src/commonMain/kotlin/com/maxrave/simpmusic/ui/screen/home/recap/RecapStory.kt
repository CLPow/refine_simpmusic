package com.maxrave.simpmusic.ui.screen.home.recap

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.maxrave.simpmusic.expect.shareImage
import com.maxrave.simpmusic.ui.icon.Close
import com.maxrave.simpmusic.ui.icon.Share
import com.maxrave.simpmusic.ui.icon.SimpIcons
import com.maxrave.simpmusic.ui.theme.typo
import kotlinx.coroutines.launch
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.stringResource
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.ytm_back
import simpmusic.composeapp.generated.resources.ytm_recap_share

class ChartLine(
    val name: String,
    val detail: String,
    val artwork: String?,
)

private const val PAGE_MS = 7_000
private const val DESIGN_WIDTH = 360f

@Composable
fun rememberTurn(): () -> Float {
    val turn = rememberInfiniteTransition().animateFloat(0f, 360f, infiniteRepeatable(tween(12_000, easing = LinearEasing), RepeatMode.Restart))
    return { turn.value }
}

@Composable
fun StoryFrame(
    look: RecapLook,
    kind: StoryKind,
    data: StoryData,
    shown: Float,
    turn: () -> Float,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier) {
        val scale = constraints.maxWidth / DESIGN_WIDTH
        CompositionLocalProvider(LocalDensity provides Density(scale, 1f)) { look.Page(kind, data, shown, turn) }
    }
}

@Composable
fun RecapStory(
    look: RecapLook,
    data: StoryData,
    start: StoryKind,
    onClose: () -> Unit,
) {
    val kinds = data.kinds
    var index by remember { mutableIntStateOf(kinds.indexOf(start).coerceAtLeast(0)) }
    var held by remember { mutableStateOf(false) }
    val progress = remember(index) { Animatable(0f) }
    val shown = remember(index) { Animatable(0f) }
    val turn = rememberTurn()
    val layer = rememberGraphicsLayer()
    val scope = rememberCoroutineScope()

    fun next() {
        if (index < kinds.lastIndex) index++ else onClose()
    }
    LaunchedEffect(index) { shown.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    LaunchedEffect(index, held) {
        if (held) return@LaunchedEffect
        progress.animateTo(1f, tween(((1 - progress.value) * PAGE_MS).toInt(), easing = LinearEasing))
        if (index < kinds.lastIndex) index++
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Box(
                Modifier
                    .weight(1f, fill = false)
                    .aspectRatio(9f / 16f)
                    .pointerInput(kinds) {
                        detectTapGestures(
                            onPress = {
                                held = true
                                tryAwaitRelease()
                                held = false
                            },
                            onLongPress = {},
                            onTap = { if (it.x < size.width / 3) index = (index - 1).coerceAtLeast(0) else next() },
                        )
                    },
            ) {
                StoryFrame(
                    look,
                    kinds[index],
                    data,
                    shown.value,
                    turn,
                    Modifier.fillMaxSize().drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    },
                )
                Column(Modifier.padding(horizontal = 10.dp, vertical = 10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        kinds.indices.forEach { bar ->
                            Box(Modifier.weight(1f).height(3.dp).clip(CircleShape).background(look.chrome.copy(alpha = 0.3f))) {
                                val filled = if (bar < index) 1f else if (bar == index) progress.value else 0f
                                Box(Modifier.fillMaxWidth(filled).height(3.dp).background(look.chrome))
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Refine Music", style = typo().bodyLarge.copy(fontWeight = FontWeight.Bold), color = look.chrome, modifier = Modifier.weight(1f))
                        IconButton(onClick = onClose) {
                            Icon(SimpIcons.Close, contentDescription = stringResource(Res.string.ytm_back), tint = look.chrome)
                        }
                    }
                }
            }
            Row(
                Modifier
                    .padding(horizontal = 16.dp, vertical = 16.dp)
                    .widthIn(max = 420.dp)
                    .fillMaxWidth()
                    .height(48.dp)
                    .clip(CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.3f), CircleShape)
                    .clickable(role = Role.Button) {
                        scope.launch { shareImage(layer.toImageBitmap(), "${data.title} ${kinds[index].name}") }
                    },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(SimpIcons.Share, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.ytm_recap_share), style = typo().bodyLarge, color = Color.White)
            }
        }
    }
}

@Composable
fun MonthGrid(
    data: StoryData,
    ink: Color,
    draw: DrawScope.(day: Int, listened: Boolean, cell: Size) -> Unit,
) {
    val columns = if (data.months.size == 1) 1 else 3
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        data.months.chunked(columns).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                row.forEach { month ->
                    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            month.month.name.take(3),
                            style = typo().labelMedium.copy(fontSize = if (columns == 1) 24.sp else 12.sp, fontWeight = FontWeight.Bold),
                            color = ink,
                        )
                        Spacer(Modifier.height(4.dp))
                        val offset = month.dayOfWeek.isoDayNumber - 1
                        val first = month.toEpochDays().toLong()
                        Canvas(Modifier.fillMaxWidth().aspectRatio(7f / 6f)) {
                            val cell = Size(size.width / 7, size.height / 6)
                            repeat(month.daysInMonth()) { day ->
                                val slot = day + offset
                                translate(slot % 7 * cell.width, slot / 7 * cell.height) { draw(day + 1, first + day in data.listened, cell) }
                            }
                        }
                    }
                }
            }
        }
    }
}
