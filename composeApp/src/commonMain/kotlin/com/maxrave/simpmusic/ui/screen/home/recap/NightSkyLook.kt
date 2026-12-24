package com.maxrave.simpmusic.ui.screen.home.recap

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.maxrave.simpmusic.ui.component.ytm.Thumb
import com.maxrave.simpmusic.ui.theme.typo
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.stringResource
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.recap_2027_digits
import simpmusic.composeapp.generated.resources.recap_2027_helmet
import simpmusic.composeapp.generated.resources.recap_2027_planet
import simpmusic.composeapp.generated.resources.recap_2027_rocket
import simpmusic.composeapp.generated.resources.recap_2027_star
import simpmusic.composeapp.generated.resources.recap_2027_ufo
import simpmusic.composeapp.generated.resources.ytm_recap
import simpmusic.composeapp.generated.resources.ytm_recap_by
import simpmusic.composeapp.generated.resources.ytm_recap_days_title
import simpmusic.composeapp.generated.resources.ytm_recap_intro
import simpmusic.composeapp.generated.resources.ytm_recap_streak
import simpmusic.composeapp.generated.resources.ytm_recap_top_album
import simpmusic.composeapp.generated.resources.ytm_recap_top_artist
import simpmusic.composeapp.generated.resources.ytm_recap_top_artists
import simpmusic.composeapp.generated.resources.ytm_recap_top_song
import simpmusic.composeapp.generated.resources.ytm_recap_top_songs

private val Night = Color(0xFF09081F)
private val Glass = Color(0xFFFFFFFF)
private val Mint = Color(0xFF7DF0E3)
private val Rose = Color(0xFFFF8FC7)
private val Violet = Color(0xFF7A4DFF)
private val Moon = Color(0xFFFFE9B8)

object NightSkyLook : RecapLook {
    override val year = 2027
    override val chrome = Color.White
    override val accent = Mint
    override val onAccent = Night

    private fun aurora(kind: StoryKind) =
        when (kind.ordinal % 3) {
            0 -> listOf(Violet, Rose, Mint)
            1 -> listOf(Color(0xFF1E7BFF), Mint, Violet)
            else -> listOf(Rose, Violet, Color(0xFFFF9A5A))
        }

    private fun prop(kind: StoryKind) =
        when (kind) {
            StoryKind.TopSongs -> Res.drawable.recap_2027_rocket
            StoryKind.TopArtists, StoryKind.TopArtist -> Res.drawable.recap_2027_helmet
            StoryKind.TopAlbum -> Res.drawable.recap_2027_ufo
            StoryKind.Summary -> Res.drawable.recap_2027_star
            else -> Res.drawable.recap_2027_planet
        }

    @Composable
    override fun Art(
        kind: StoryKind,
        turn: () -> Float,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().clipToBounds()) { sky(aurora(kind), turn(), 26) }
            Prop(prop(kind), if (kind == StoryKind.Intro) 210.dp else 124.dp, 1f, turn, Modifier.offset(y = (-14).dp))
        }
    }

    @Composable
    override fun Page(
        kind: StoryKind,
        data: StoryData,
        shown: Float,
        turn: () -> Float,
    ) {
        Canvas(Modifier.fillMaxSize().clipToBounds()) {
            sky(aurora(kind), turn(), 80)
            comet(turn())
        }
        Column(
            Modifier.fillMaxSize().padding(start = 26.dp, end = 26.dp, top = 80.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (kind) {
                StoryKind.Intro -> Intro(data, shown, turn)
                StoryKind.Time -> Time(data, shown, turn)
                StoryKind.TopSong -> {
                    val top = data.recap.songs.first()
                    Reveal(
                        stringResource(Res.string.ytm_recap_top_song),
                        top.song.title,
                        stringResource(Res.string.ytm_recap_by, top.song.artistName.orEmpty().joinToString(", ")),
                        amountLabel(top.plays, top.minutes, data.timed),
                        top.song.thumbnails,
                        Res.drawable.recap_2027_star,
                        false,
                        shown,
                        turn,
                    )
                }
                StoryKind.TopArtist -> {
                    val top = data.recap.artists.first()
                    Reveal(stringResource(Res.string.ytm_recap_top_artist), top.name, null, amountLabel(top.plays, top.minutes, data.timed), top.artwork, Res.drawable.recap_2027_helmet, true, shown, turn)
                }
                StoryKind.TopAlbum -> {
                    val top = data.recap.albums.first()
                    Reveal(stringResource(Res.string.ytm_recap_top_album), top.name, null, amountLabel(top.plays, top.minutes, data.timed), top.artwork, Res.drawable.recap_2027_ufo, false, shown, turn)
                }
                StoryKind.TopSongs ->
                    Chart(
                        stringResource(Res.string.ytm_recap_top_songs),
                        data.recap.songs.take(5).map { ChartLine(it.song.title, it.song.artistName.orEmpty().joinToString(", "), it.song.thumbnails) },
                        Res.drawable.recap_2027_rocket,
                        false,
                        shown,
                        turn,
                    )
                StoryKind.TopArtists ->
                    Chart(
                        stringResource(Res.string.ytm_recap_top_artists),
                        data.recap.artists.take(5).map { ChartLine(it.name, amountLabel(it.plays, it.minutes, data.timed), it.artwork) },
                        Res.drawable.recap_2027_helmet,
                        true,
                        shown,
                        turn,
                    )
                StoryKind.Days -> Days(data, shown, turn)
                StoryKind.Summary -> Summary(data, turn)
            }
        }
    }

    @Composable
    private fun Intro(
        data: StoryData,
        shown: Float,
        turn: () -> Float,
    ) {
        Box(Modifier.size(330.dp), contentAlignment = Alignment.Center) {
            Prop(if (data.name == year.toString()) Res.drawable.recap_2027_digits else Res.drawable.recap_2027_planet, 310.dp, shown, turn)
        }
        Spacer(Modifier.height(22.dp))
        Label(if (data.name == year.toString()) stringResource(Res.string.ytm_recap) else data.name, 40.sp, Moon)
        Spacer(Modifier.height(10.dp))
        Label(stringResource(Res.string.ytm_recap_intro, data.title), 18.sp, Color.White, FontWeight.Normal)
    }

    @Composable
    private fun Time(
        data: StoryData,
        shown: Float,
        turn: () -> Float,
    ) {
        Label(stringResource(data.headline), 22.sp, Color.White, FontWeight.Normal)
        Box(Modifier.size(320.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { orbit(center, size.minDimension * 0.42f, turn(), shown) }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val total = if (data.showsMinutes) data.recap.minutes else data.recap.plays
                Label(grouped((total * shown).toLong()), 62.sp, Moon)
                Label(data.unit(), 21.sp, Color.White)
            }
            Prop(
                Res.drawable.recap_2027_ufo,
                120.dp,
                shown,
                turn,
                Modifier.graphicsLayer {
                    val angle = (turn() - 60) * PI / 180
                    translationX = 134.dp.toPx() * cos(angle).toFloat()
                    translationY = 134.dp.toPx() * sin(angle).toFloat()
                },
            )
        }
        Spacer(Modifier.height(26.dp))
        Pane {
            Label(songsLabel(data.recap.songCount), 21.sp, Mint)
            if (data.recap.longestStreak > 1) {
                Label(stringResource(Res.string.ytm_recap_streak, daysLabel(data.recap.longestStreak)), 15.sp, Color.White, FontWeight.Normal)
            }
        }
    }

    @Composable
    private fun Reveal(
        label: String,
        name: String,
        by: String?,
        amount: String,
        artwork: String?,
        prop: DrawableResource,
        round: Boolean,
        shown: Float,
        turn: () -> Float,
    ) {
        Label(label, 25.sp, Mint)
        Box(Modifier.fillMaxWidth().height(310.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                glow(center, size.minDimension * 0.62f, Moon.copy(alpha = 0.45f))
                orbit(center, size.minDimension * 0.45f, turn(), shown)
            }
            Box(
                Modifier
                    .graphicsLayer { scaleX = overshoot(shown); scaleY = scaleX }
                    .clip(if (round) CircleShape else RoundedCornerShape(28.dp))
                    .border(3.dp, Brush.sweepGradient(listOf(Mint, Violet, Rose, Moon, Mint)), if (round) CircleShape else RoundedCornerShape(28.dp))
                    .sheen(turn, 0.3f),
            ) { Thumb(artwork, 204.dp, if (round) CircleShape else RoundedCornerShape(28.dp)) }
            Prop(prop, 140.dp, shown, turn, Modifier.align(Alignment.BottomEnd).offset(x = 6.dp, y = 4.dp), phase = 100f)
        }
        Spacer(Modifier.height(8.dp))
        Pane {
            Label(name, 26.sp, Color.White)
            if (!by.isNullOrBlank()) Label(by, 15.sp, Color.White.copy(alpha = 0.8f), FontWeight.Normal)
            Label(amount, 20.sp, Moon)
        }
    }

    @Composable
    private fun Chart(
        title: String,
        lines: List<ChartLine>,
        prop: DrawableResource,
        round: Boolean,
        shown: Float,
        turn: () -> Float,
    ) {
        Box(Modifier.fillMaxWidth().height(86.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) { Label(title, 30.sp, Moon) }
            Prop(prop, 126.dp, shown, turn, Modifier.align(Alignment.CenterEnd).offset(x = 14.dp, y = (-6).dp))
        }
        lines.forEachIndexed { index, line ->
            val side = if (index == 0) 96.dp else 62.dp
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(start = if (index % 2 == 0) 0.dp else 36.dp, top = 6.dp, bottom = 6.dp)
                    .graphicsLayer {
                        val step = (shown * 2f - index * 0.2f).coerceIn(0f, 1f)
                        alpha = step
                        translationY = (1 - step) * size.height + wave(turn(), 2, index * 70f) * 2.dp.toPx()
                    },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier
                        .drawBehind { glow(center, size.minDimension * 0.75f, (if (index == 0) Moon else Violet).copy(alpha = 0.55f)) }
                        .border(2.dp, Brush.sweepGradient(listOf(Mint, Violet, Rose, Mint)), if (round) CircleShape else RoundedCornerShape(18.dp))
                        .padding(4.dp),
                ) { Thumb(line.artwork, side, if (round) CircleShape else RoundedCornerShape(15.dp)) }
                Column(Modifier.padding(start = 14.dp)) {
                    Text("${index + 1}", style = typo().bodyMedium.copy(fontSize = 15.sp, fontWeight = FontWeight.Bold), color = Mint)
                    Text(line.name, style = typo().bodyLarge.copy(fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(line.detail, style = typo().bodyMedium.copy(fontSize = 13.sp), color = Color.White.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    @Composable
    private fun Days(
        data: StoryData,
        shown: Float,
        turn: () -> Float,
    ) {
        Label(stringResource(Res.string.ytm_recap_days_title), 18.sp, Color.White, FontWeight.Normal)
        Label(daysLabel(data.daysShown), 40.sp, Moon)
        Spacer(Modifier.height(16.dp))
        MonthGrid(data, Mint) { day, listened, cell ->
            val at = Offset(cell.width / 2, cell.height / 2)
            if (listened) {
                sparkle(at, cell.minDimension * (0.5f + 0.08f * wave(turn(), 4, day * 50f)) * shown, Moon)
            } else {
                drawCircle(Color.White.copy(alpha = 0.28f), cell.minDimension * 0.11f, at)
            }
        }
    }

    @Composable
    private fun Summary(
        data: StoryData,
        turn: () -> Float,
    ) {
        Pane(Modifier.sheen(turn, 0.12f)) {
            Label(data.title, 28.sp, Moon)
            Label(amountLabel(data.recap.plays, data.recap.minutes, data.timed), 20.sp, Mint)
            Box(Modifier.fillMaxWidth().height(196.dp)) {
                Box(Modifier.align(Alignment.CenterStart)) { Thumb(data.recap.songs.first().song.thumbnails, 144.dp, RoundedCornerShape(24.dp)) }
                data.recap.artists.firstOrNull()?.let { Box(Modifier.align(Alignment.BottomEnd)) { Thumb(it.artwork, 122.dp, CircleShape) } }
                Prop(Res.drawable.recap_2027_star, 104.dp, 1f, turn, Modifier.align(Alignment.TopEnd).offset(x = (-34).dp, y = (-4).dp))
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Names(stringResource(Res.string.ytm_recap_top_songs), data.recap.songs.take(5).map { it.song.title }, Modifier.weight(1f))
                Names(stringResource(Res.string.ytm_recap_top_artists), data.recap.artists.take(5).map { it.name }, Modifier.weight(1f))
            }
            Spacer(Modifier.height(12.dp))
            Label("Refine Music", 13.sp, Color.White.copy(alpha = 0.75f))
        }
    }

    @Composable
    private fun Pane(
        modifier: Modifier = Modifier,
        content: @Composable () -> Unit,
    ) {
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Brush.linearGradient(listOf(Glass.copy(alpha = 0.22f), Glass.copy(alpha = 0.06f), Glass.copy(alpha = 0.13f))))
                .border(1.dp, Brush.linearGradient(listOf(Glass.copy(alpha = 0.7f), Glass.copy(alpha = 0.1f), Mint.copy(alpha = 0.5f))), shape)
                .then(modifier)
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(5.dp),
        ) { content() }
    }

    @Composable
    private fun Names(
        title: String,
        names: List<String>,
        modifier: Modifier,
    ) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = typo().labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), color = Mint, maxLines = 1)
            names.forEachIndexed { index, name ->
                Text("${index + 1}  $name", style = typo().bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp), color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    @Composable
    private fun Label(
        text: String,
        fontSize: TextUnit,
        color: Color,
        weight: FontWeight = FontWeight.Bold,
    ) {
        Text(
            text,
            style = typo().titleLarge.copy(fontSize = fontSize, lineHeight = fontSize * 1.15f, fontWeight = weight),
            color = color,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }

    private fun DrawScope.sky(
        colors: List<Color>,
        turn: Float,
        stars: Int,
    ) {
        drawRect(Night)
        val drift = size.width * 0.06f
        glow(Offset(size.width * 0.1f + wave(turn) * drift, size.height * 0.2f), size.maxDimension * 0.5f, colors[0].copy(alpha = 0.75f))
        glow(Offset(size.width + wave(turn, 1, 120f) * drift, size.height * 0.48f), size.maxDimension * 0.42f, colors[1].copy(alpha = 0.5f))
        glow(Offset(size.width * 0.15f + wave(turn, 1, 240f) * drift, size.height * 0.95f), size.maxDimension * 0.42f, colors[2].copy(alpha = 0.42f))
        repeat(stars) { star ->
            val at = Offset((star * 73 % 101) / 101f * size.width, (star * 47 % 97) / 97f * size.height)
            val light = 0.45f + 0.4f * wave(turn, 3, star * 40f)
            if (star % 11 == 0) {
                sparkle(at, size.width * 0.016f * (0.7f + light), Color.White.copy(alpha = light))
            } else {
                drawCircle(Color.White.copy(alpha = light), size.width * (0.0016f + 0.001f * (star % 4)), at)
            }
        }
    }

    private fun DrawScope.comet(turn: Float) {
        val run = (turn % 360) / 360 * 4
        if (run > 1f) return
        val head = Offset(size.width * (1.1f - run * 1.4f), size.height * (0.05f + run * 0.35f))
        val tail = Offset(head.x + size.width * 0.28f, head.y - size.height * 0.07f)
        drawLine(Brush.linearGradient(listOf(Color.White, Color.Transparent), head, tail), head, tail, size.width * 0.008f)
        glow(head, size.width * 0.03f, Color.White)
    }

    private fun DrawScope.orbit(
        at: Offset,
        radius: Float,
        turn: Float,
        shown: Float,
    ) {
        rotate(turn, at) {
            drawArc(
                Brush.sweepGradient(listOf(Mint.copy(alpha = 0f), Mint, Violet, Rose, Mint.copy(alpha = 0f)), at),
                0f,
                360f * shown,
                false,
                Offset(at.x - radius, at.y - radius),
                Size(radius * 2, radius * 2),
                style = Stroke(radius * 0.03f),
            )
        }
    }

    private fun DrawScope.sparkle(
        at: Offset,
        radius: Float,
        color: Color,
    ) {
        glow(at, radius * 1.3f, color.copy(alpha = color.alpha * 0.4f))
        drawPath(
            Path().apply {
                moveTo(at.x, at.y - radius)
                quadraticTo(at.x, at.y, at.x + radius, at.y)
                quadraticTo(at.x, at.y, at.x, at.y + radius)
                quadraticTo(at.x, at.y, at.x - radius, at.y)
                quadraticTo(at.x, at.y, at.x, at.y - radius)
                close()
            },
            color,
        )
    }
}
