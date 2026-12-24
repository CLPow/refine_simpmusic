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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import simpmusic.composeapp.generated.resources.recap_2026_crate
import simpmusic.composeapp.generated.resources.recap_2026_digits
import simpmusic.composeapp.generated.resources.recap_2026_mic
import simpmusic.composeapp.generated.resources.recap_2026_trophy
import simpmusic.composeapp.generated.resources.recap_2026_turntable
import simpmusic.composeapp.generated.resources.recap_2026_vinyl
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

private val Cream = Color(0xFFFBF1DC)
private val Ink = Color(0xFF241A14)
private val Tomato = Color(0xFFE4492F)
private val Mustard = Color(0xFFF7BC36)
private val Teal = Color(0xFF1F9187)
private val Pink = Color(0xFFF7ACA3)

object RecordShopLook : RecapLook {
    override val year = 2026
    override val chrome = Ink
    override val accent = Mustard
    override val onAccent = Ink

    private fun ground(kind: StoryKind) =
        when (kind) {
            StoryKind.Intro, StoryKind.TopAlbum -> Color(0xFFF9A83A)
            StoryKind.Time, StoryKind.TopArtists -> Color(0xFFF58E84)
            StoryKind.TopSong, StoryKind.Days -> Color(0xFFF3D9A6)
            StoryKind.TopSongs, StoryKind.Summary -> Color(0xFF6CC3B7)
            StoryKind.TopArtist -> Color(0xFFF27E54)
        }

    private fun prop(kind: StoryKind) =
        when (kind) {
            StoryKind.TopSongs -> Res.drawable.recap_2026_trophy
            StoryKind.TopArtists, StoryKind.TopArtist -> Res.drawable.recap_2026_mic
            StoryKind.TopAlbum -> Res.drawable.recap_2026_crate
            StoryKind.Summary -> Res.drawable.recap_2026_vinyl
            else -> Res.drawable.recap_2026_turntable
        }

    @Composable
    override fun Art(
        kind: StoryKind,
        turn: () -> Float,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize().clipToBounds()) {
                room(ground(kind), Offset(size.width / 2, size.height * 0.45f), 0f)
                shade(Offset(size.width / 2, size.height * 0.72f), size.minDimension * 0.42f)
            }
            Prop(prop(kind), if (kind == StoryKind.Intro) 200.dp else 124.dp, 1f, turn, Modifier.offset(y = (-14).dp))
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
            room(ground(kind), Offset(size.width / 2, size.height * 0.4f), turn() / 12)
            confetti(turn(), shown, if (kind == StoryKind.Days) 0.35f else 0.9f)
        }
        Column(
            Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 76.dp, bottom = 20.dp),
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
                        Res.drawable.recap_2026_turntable,
                        false,
                        shown,
                        turn,
                    )
                }
                StoryKind.TopArtist -> {
                    val top = data.recap.artists.first()
                    Reveal(stringResource(Res.string.ytm_recap_top_artist), top.name, null, amountLabel(top.plays, top.minutes, data.timed), top.artwork, Res.drawable.recap_2026_mic, true, shown, turn)
                }
                StoryKind.TopAlbum -> {
                    val top = data.recap.albums.first()
                    Reveal(stringResource(Res.string.ytm_recap_top_album), top.name, null, amountLabel(top.plays, top.minutes, data.timed), top.artwork, Res.drawable.recap_2026_crate, false, shown, turn)
                }
                StoryKind.TopSongs ->
                    Chart(
                        stringResource(Res.string.ytm_recap_top_songs),
                        data.recap.songs.take(5).map { ChartLine(it.song.title, it.song.artistName.orEmpty().joinToString(", "), it.song.thumbnails) },
                        Res.drawable.recap_2026_trophy,
                        false,
                        shown,
                        turn,
                    )
                StoryKind.TopArtists ->
                    Chart(
                        stringResource(Res.string.ytm_recap_top_artists),
                        data.recap.artists.take(5).map { ChartLine(it.name, amountLabel(it.plays, it.minutes, data.timed), it.artwork) },
                        Res.drawable.recap_2026_mic,
                        true,
                        shown,
                        turn,
                    )
                StoryKind.Days -> Days(data, shown)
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
        val dated = data.name == year.toString()
        Box(Modifier.size(320.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) { shade(Offset(size.width / 2, size.height * 0.95f), size.width * 0.4f) }
            Prop(if (dated) Res.drawable.recap_2026_digits else Res.drawable.recap_2026_turntable, 310.dp, shown, turn)
        }
        Sticker(if (dated) stringResource(Res.string.ytm_recap) else data.name, Tomato, Cream, 30.sp, -4f)
        Spacer(Modifier.height(24.dp))
        Card { Label(stringResource(Res.string.ytm_recap_intro, data.title), 21.sp, Ink) }
    }

    @Composable
    private fun Time(
        data: StoryData,
        shown: Float,
        turn: () -> Float,
    ) {
        Sticker(stringResource(data.headline), Teal, Cream, 22.sp, 3f)
        Spacer(Modifier.height(10.dp))
        Box(Modifier.width(320.dp).height(340.dp)) {
            Canvas(Modifier.size(290.dp).align(Alignment.TopCenter)) {
                shade(Offset(center.x, center.y + size.height * 0.08f), size.width * 0.52f)
                seal(center, size.minDimension / 2 * overshoot(shown), turn() / 8)
            }
            Column(Modifier.size(290.dp).align(Alignment.TopCenter), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val total = if (data.showsMinutes) data.recap.minutes else data.recap.plays
                Label(grouped((total * shown).toLong()), 60.sp, Ink)
                Label(data.unit(), 22.sp, Ink)
            }
            Prop(Res.drawable.recap_2026_turntable, 170.dp, shown, turn, Modifier.align(Alignment.BottomEnd).offset(x = 16.dp), tilt = 6f)
        }
        Spacer(Modifier.height(14.dp))
        Card {
            Label(songsLabel(data.recap.songCount), 21.sp, Ink)
            if (data.recap.longestStreak > 1) {
                Label(stringResource(Res.string.ytm_recap_streak, daysLabel(data.recap.longestStreak)), 15.sp, Ink)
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
        Sticker(label, Tomato, Cream, 24.sp, -4f)
        Spacer(Modifier.height(18.dp))
        Box(Modifier.width(312.dp).height(272.dp)) {
            Prop(Res.drawable.recap_2026_vinyl, 220.dp, shown, turn, Modifier.align(Alignment.TopEnd).graphicsLayer { translationX = -80.dp.toPx() * (1 - shown) })
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .graphicsLayer {
                        rotationZ = -4f + wave(turn(), 1, 90f) * 1.5f
                        rotationY = (1 - shown) * 90f
                        cameraDistance = 12f * density
                    }.shadow(18.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(Brush.linearGradient(listOf(Color.White, Cream, Pink)))
                    .sheen(turn)
                    .padding(12.dp),
            ) { Thumb(artwork, 200.dp, if (round) CircleShape else RoundedCornerShape(8.dp)) }
            Prop(prop, 134.dp, shown, turn, Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 6.dp), phase = 120f)
        }
        Spacer(Modifier.height(18.dp))
        Card {
            Label(name, 25.sp, Ink)
            if (!by.isNullOrBlank()) Label(by, 15.sp, Ink.copy(alpha = 0.75f))
        }
        Spacer(Modifier.height(16.dp))
        Sticker(amount, Mustard, Ink, 20.sp, 3f)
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
        Box(Modifier.fillMaxWidth().height(92.dp)) {
            Box(Modifier.align(Alignment.CenterStart)) { Sticker(title, Tomato, Cream, 25.sp, -3f) }
            Prop(prop, 118.dp, shown, turn, Modifier.align(Alignment.CenterEnd).offset(x = 14.dp, y = (-8).dp))
        }
        Spacer(Modifier.height(8.dp))
        lines.forEachIndexed { index, line ->
            val top = index == 0
            Row(
                Modifier
                    .graphicsLayer { translationX = (1 - (shown * 2f - index * 0.2f).coerceIn(0f, 1f)) * size.width * 1.2f }
                    .fillMaxWidth()
                    .padding(vertical = 5.dp)
                    .shadow(8.dp, RoundedCornerShape(16.dp))
                    .clip(RoundedCornerShape(16.dp))
                    .background(if (top) Brush.verticalGradient(listOf(Color(0xFFFFDC7A), Mustard)) else Brush.verticalGradient(listOf(Color.White, Cream)))
                    .then(if (top) Modifier.sheen(turn) else Modifier)
                    .padding(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(38.dp), contentAlignment = Alignment.Center) { Label("${index + 1}", 28.sp, Tomato) }
                Thumb(line.artwork, if (top) 78.dp else 56.dp, if (round) CircleShape else RoundedCornerShape(10.dp))
                Column(Modifier.padding(start = 12.dp)) {
                    Text(line.name, style = typo().bodyLarge.copy(fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(line.detail, style = typo().bodyMedium.copy(fontSize = 13.sp), color = Ink.copy(alpha = 0.75f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }

    @Composable
    private fun Days(
        data: StoryData,
        shown: Float,
    ) {
        Sticker(stringResource(Res.string.ytm_recap_days_title) + " " + daysLabel(data.daysShown), Teal, Cream, 20.sp, -2f)
        Spacer(Modifier.height(18.dp))
        Card {
            MonthGrid(data, Ink) { _, listened, cell ->
                val center = Offset(cell.width / 2, cell.height / 2)
                val radius = cell.minDimension * 0.42f
                if (listened) {
                    drawCircle(Brush.radialGradient(listOf(Color(0xFFFF9A7A), Tomato), Offset(center.x - radius * 0.3f, center.y - radius * 0.4f), radius * 1.3f), radius * shown, center)
                } else {
                    drawCircle(Ink.copy(alpha = 0.10f), radius, center)
                }
            }
        }
    }

    @Composable
    private fun Summary(
        data: StoryData,
        turn: () -> Float,
    ) {
        Box(Modifier.fillMaxWidth()) {
            Column(
                Modifier
                    .padding(top = 26.dp)
                    .fillMaxWidth()
                    .shadow(20.dp, RoundedCornerShape(24.dp))
                    .clip(RoundedCornerShape(24.dp))
                    .background(Brush.linearGradient(listOf(Color.White, Cream, Pink)))
                    .sheen(turn, 0.35f)
                    .padding(18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(Modifier.padding(end = 76.dp).height(56.dp), contentAlignment = Alignment.Center) { Label(data.title, 25.sp, Tomato) }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Thumb(data.recap.songs.first().song.thumbnails, 116.dp, RoundedCornerShape(12.dp))
                    data.recap.artists.firstOrNull()?.let { Thumb(it.artwork, 116.dp, CircleShape) }
                }
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Names(stringResource(Res.string.ytm_recap_top_songs), data.recap.songs.take(5).map { it.song.title }, Modifier.weight(1f))
                    Names(stringResource(Res.string.ytm_recap_top_artists), data.recap.artists.take(5).map { it.name }, Modifier.weight(1f))
                }
                Spacer(Modifier.height(18.dp))
                Sticker(amountLabel(data.recap.plays, data.recap.minutes, data.timed), Mustard, Ink, 24.sp, -3f)
                Spacer(Modifier.height(12.dp))
                Label("Refine Music", 13.sp, Ink)
            }
            Prop(Res.drawable.recap_2026_trophy, 124.dp, 1f, turn, Modifier.align(Alignment.TopEnd).offset(x = 12.dp, y = (-14).dp), tilt = 8f)
        }
    }

    @Composable
    private fun Sticker(
        text: String,
        fill: Color,
        ink: Color,
        fontSize: TextUnit,
        tilt: Float,
    ) {
        Box(
            Modifier
                .rotate(tilt)
                .shadow(10.dp, RoundedCornerShape(14.dp))
                .background(Brush.verticalGradient(listOf(lerp(fill, Color.White, 0.28f), fill, lerp(fill, Color.Black, 0.12f))), RoundedCornerShape(14.dp))
                .border(1.5.dp, Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.8f), Color.Transparent)), RoundedCornerShape(14.dp))
                .padding(horizontal = 18.dp, vertical = 9.dp),
        ) { Label(text, fontSize, ink) }
    }

    @Composable
    private fun Card(content: @Composable () -> Unit) {
        Column(
            Modifier
                .fillMaxWidth()
                .shadow(14.dp, RoundedCornerShape(20.dp))
                .background(Brush.verticalGradient(listOf(Color.White, Cream)), RoundedCornerShape(20.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) { content() }
    }

    @Composable
    private fun Names(
        title: String,
        names: List<String>,
        modifier: Modifier,
    ) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(title, style = typo().labelMedium.copy(fontSize = 13.sp, fontWeight = FontWeight.Bold), color = Tomato, maxLines = 1)
            names.forEachIndexed { index, name ->
                Text("${index + 1}  $name", style = typo().bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp), color = Ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

    private fun DrawScope.room(
        color: Color,
        from: Offset,
        turn: Float,
    ) {
        drawRect(color)
        val reach = size.width + size.height
        rotate(turn, from) {
            repeat(12) { ray ->
                val a = ray * PI / 6
                val b = a + PI / 12
                drawPath(
                    Path().apply {
                        moveTo(from.x, from.y)
                        lineTo(from.x + reach * cos(a).toFloat(), from.y + reach * sin(a).toFloat())
                        lineTo(from.x + reach * cos(b).toFloat(), from.y + reach * sin(b).toFloat())
                        close()
                    },
                    Brush.radialGradient(listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.10f)), from, reach * 0.7f),
                )
            }
        }
        glow(from, size.minDimension * 0.75f, Color.White.copy(alpha = 0.55f))
        drawRect(Brush.verticalGradient(0.55f to Color.Transparent, 1f to lerp(color, Color(0xFF5A1D10), 0.55f).copy(alpha = 0.55f)))
    }

    private fun DrawScope.shade(
        at: Offset,
        radius: Float,
    ) = glow(at, radius, Ink.copy(alpha = 0.38f))

    private fun DrawScope.confetti(
        turn: Float,
        shown: Float,
        strength: Float,
    ) {
        val colors = listOf(Tomato, Mustard, Teal, Cream, Pink)
        repeat(26) { piece ->
            val fall = (piece * 0.137f + turn / 360f * (1 + piece % 2)) % 1f
            val x = (piece * 61 % 101) / 101f * size.width + wave(turn, 2, piece * 40f) * size.width * 0.02f
            val at = Offset(x, fall * size.height * 1.1f - size.height * 0.05f)
            val side = size.width * (0.016f + 0.006f * (piece % 3))
            rotate(turn * (1 + piece % 3) + piece * 50, at) {
                val flip = 0.35f + 0.65f * kotlin.math.abs(wave(turn, 4, piece * 33f))
                drawRoundRect(
                    colors[piece % colors.size].copy(alpha = strength * shown),
                    Offset(at.x - side, at.y - side * flip / 2),
                    Size(side * 2, side * flip),
                    CornerRadius(side * 0.3f),
                )
            }
        }
    }

    private fun DrawScope.seal(
        at: Offset,
        radius: Float,
        turn: Float,
    ) {
        val path = Path()
        repeat(48) { point ->
            val reach = if (point % 2 == 0) radius else radius * 0.89f
            val angle = (point * 7.5 + turn) * PI / 180
            val x = at.x + reach * cos(angle).toFloat()
            val y = at.y + reach * sin(angle).toFloat()
            if (point == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        drawPath(path, Brush.linearGradient(listOf(Color(0xFFFFE9A0), Mustard, Color(0xFFE08A1E)), Offset(at.x - radius, at.y - radius), Offset(at.x + radius, at.y + radius)))
        drawCircle(Color.White.copy(alpha = 0.55f), radius * 0.8f, at, style = Stroke(radius * 0.015f))
    }
}
