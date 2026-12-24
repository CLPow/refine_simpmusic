package com.maxrave.simpmusic.ui.screen.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController
import com.maxrave.domain.data.model.browse.album.Track
import com.maxrave.domain.data.model.recap.Recap
import com.maxrave.domain.data.model.recap.RecapEntry
import com.maxrave.domain.extension.now
import com.maxrave.domain.repository.ArtistRepository
import com.maxrave.domain.repository.SongRepository
import com.maxrave.domain.utils.toTrack
import com.maxrave.simpmusic.ui.component.ytm.Thumb
import com.maxrave.simpmusic.ui.component.ytm.Ytm
import com.maxrave.simpmusic.ui.component.ytm.YtmChips
import com.maxrave.simpmusic.ui.component.ytm.YtmShelfHeader
import com.maxrave.simpmusic.ui.component.ytm.YtmSongRow
import com.maxrave.simpmusic.ui.component.ytm.YtmTopBar
import com.maxrave.simpmusic.ui.component.ytm.playAll
import com.maxrave.simpmusic.ui.icon.PlayArrow
import com.maxrave.simpmusic.ui.icon.SimpIcons
import com.maxrave.simpmusic.ui.navigation.destination.list.AlbumDestination
import com.maxrave.simpmusic.ui.navigation.destination.list.ArtistDestination
import com.maxrave.simpmusic.ui.screen.home.recap.StoryData
import com.maxrave.simpmusic.ui.screen.home.recap.StoryKind
import com.maxrave.simpmusic.ui.screen.home.recap.RecapLook
import com.maxrave.simpmusic.ui.screen.home.recap.RecapStory
import com.maxrave.simpmusic.ui.screen.home.recap.recapLook
import com.maxrave.simpmusic.ui.screen.home.recap.rememberTurn
import com.maxrave.simpmusic.ui.screen.home.recap.amountLabel
import com.maxrave.simpmusic.ui.theme.typo
import com.maxrave.simpmusic.viewModel.SharedViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.lastOrNull
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.ytm_play_all
import simpmusic.composeapp.generated.resources.ytm_recap
import simpmusic.composeapp.generated.resources.ytm_recap_all
import simpmusic.composeapp.generated.resources.ytm_recap_empty
import simpmusic.composeapp.generated.resources.ytm_recap_play
import simpmusic.composeapp.generated.resources.ytm_recap_repeat
import simpmusic.composeapp.generated.resources.ytm_recap_source
import simpmusic.composeapp.generated.resources.ytm_recap_story
import simpmusic.composeapp.generated.resources.ytm_recap_title
import simpmusic.composeapp.generated.resources.ytm_recap_top_albums
import simpmusic.composeapp.generated.resources.ytm_recap_top_artists
import simpmusic.composeapp.generated.resources.ytm_recap_top_songs

private class RecapPeriod(
    val name: String,
    val year: Int,
    val days: LongRange?,
    val months: List<LocalDate>,
)

private fun days(
    from: LocalDate,
    until: LocalDate,
) = from.toEpochDays().toLong() until until.toEpochDays().toLong()

private fun monthsOf(year: Int) = (1..12).map { LocalDate(year, it, 1) }

private const val SONGS_SHOWN = 10
private const val REPEATS_SHOWN = 10

@Composable
fun RecapScreen(
    navController: NavController,
    innerPadding: PaddingValues,
    songRepository: SongRepository = koinInject(),
    artistRepository: ArtistRepository = koinInject(),
    sharedViewModel: SharedViewModel = koinInject(),
) {
    val today = remember { now().date }
    val allTime = stringResource(Res.string.ytm_recap_all)
    var years by remember { mutableStateOf(listOf(today.year)) }
    val periods =
        remember(years, allTime) {
            val month = LocalDate(today.year, today.month, 1)
            val monthName = today.month.name.lowercase().replaceFirstChar { it.uppercase() }
            listOf(RecapPeriod(allTime, today.year, null, monthsOf(today.year))) +
                years.map { RecapPeriod(it.toString(), it, days(LocalDate(it, 1, 1), LocalDate(it + 1, 1, 1)), monthsOf(it)) } +
                RecapPeriod(monthName, today.year, days(month, month.plus(1, DateTimeUnit.MONTH)), listOf(month))
        }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val period = periods[selected.coerceIn(periods.indices)]
    var recap by remember { mutableStateOf<Recap?>(null) }
    var repeats by remember { mutableStateOf<List<Track>>(emptyList()) }
    var story by remember { mutableStateOf<StoryKind?>(null) }

    LaunchedEffect(Unit) {
        years =
            (songRepository.getRecap(null).days.map { LocalDate.fromEpochDays(it).year } + today.year)
                .distinct()
                .sortedDescending()
    }
    LaunchedEffect(period) {
        val loaded = songRepository.getRecap(period.days)
        recap =
            loaded.copy(
                artists =
                    loaded.artists.map { artist ->
                        val photo = artist.id?.let { artistRepository.getArtistById(it).first()?.thumbnails }
                        if (photo.isNullOrBlank()) artist else artist.copy(artwork = photo)
                    },
            )
    }
    LaunchedEffect(Unit) {
        repeats =
            songRepository
                .getYouTubeHistory()
                .lastOrNull()
                ?.data
                .orEmpty()
                .flatMap { it.second }
                .groupBy { it.videoId }
                .values
                .filter { it.size > 1 }
                .sortedByDescending { it.size }
                .take(REPEATS_SHOWN)
                .map { it.first() }
    }

    val title = stringResource(Res.string.ytm_recap_title, period.name)
    val current = recap
    val look = recapLook(period.year)
    val data = remember(current, period, title) { current?.takeIf { it.songs.isNotEmpty() }?.let { StoryData(period.name, title, it, period.days != null, period.months) } }
    val tracks = remember(current) { current?.songs.orEmpty().map { it.song.toTrack() } }
    val turn = rememberTurn()

    Column(Modifier.fillMaxSize().background(Ytm.Background)) {
        YtmTopBar(
            navController = navController,
            title = stringResource(Res.string.ytm_recap),
            onBack = { navController.navigateUp() },
            background = Ytm.Background,
            showActions = false,
        )
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = innerPadding.calculateBottomPadding() + 16.dp)) {
            item(key = "periods") {
                YtmChips(
                    labels = periods.map { it.name },
                    selected = selected,
                    onSelect = { selected = it },
                    modifier = Modifier.padding(vertical = 8.dp),
                )
            }
            if (current != null && current.songs.isEmpty()) {
                item(key = "empty") {
                    Text(
                        stringResource(Res.string.ytm_recap_empty),
                        style = typo().bodyLarge,
                        color = Ytm.TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth().padding(32.dp),
                    )
                }
            }
            if (current != null && data != null) {
                item(key = "hero") {
                    Hero(data, look, turn, onStory = { story = StoryKind.Intro }, onPlay = { playAll(tracks, title, sharedViewModel) })
                }
                if (look != null) {
                    item(key = "stories") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(data.kinds.filter { it.hasCard }) { kind -> StoryCard(look, kind, turn) { story = kind } }
                        }
                    }
                }
                item(key = "songs") {
                    YtmShelfHeader(
                        title = stringResource(Res.string.ytm_recap_top_songs),
                        actionLabel = stringResource(Res.string.ytm_play_all),
                        onAction = { playAll(tracks, title, sharedViewModel) },
                    )
                }
                itemsIndexed(current.songs.take(SONGS_SHOWN), key = { _, entry -> "song|${entry.song.videoId}" }) { index, entry ->
                    YtmSongRow(
                        title = entry.song.title,
                        subtitle = listOf(entry.song.artistName.orEmpty().joinToString(", "), amountLabel(entry.plays, entry.minutes, data.timed)).filter { it.isNotBlank() }.joinToString(" \u2022 "),
                        thumbnail = entry.song.thumbnails,
                        leading = {
                            Rank(index + 1)
                            Spacer(Modifier.width(12.dp))
                            Thumb(entry.song.thumbnails, 48.dp, RoundedCornerShape(2.dp))
                        },
                        onClick = { playAll(tracks, title, sharedViewModel, startIndex = index) },
                    )
                }
                if (current.artists.isNotEmpty()) {
                    item(key = "artists") {
                        EntryShelf(stringResource(Res.string.ytm_recap_top_artists), current.artists, data.timed, round = true) { id ->
                            navController.navigate(ArtistDestination(channelId = id))
                        }
                    }
                }
                if (current.albums.isNotEmpty()) {
                    item(key = "albums") {
                        EntryShelf(stringResource(Res.string.ytm_recap_top_albums), current.albums, data.timed, round = false) { id ->
                            navController.navigate(AlbumDestination(browseId = id))
                        }
                    }
                }
            }
            if (repeats.isNotEmpty()) {
                item(key = "repeats") { YtmShelfHeader(title = stringResource(Res.string.ytm_recap_repeat)) }
                itemsIndexed(repeats, key = { _, track -> "repeat|${track.videoId}" }) { index, track ->
                    val shelf = stringResource(Res.string.ytm_recap_repeat)
                    YtmSongRow(
                        title = track.title,
                        subtitle = track.artists.orEmpty().joinToString(", ") { it.name },
                        thumbnail = track.thumbnails?.lastOrNull()?.url,
                        onClick = { playAll(repeats, shelf, sharedViewModel, startIndex = index) },
                    )
                }
            }
            if (current != null) {
                item(key = "source") {
                    Text(
                        stringResource(Res.string.ytm_recap_source),
                        style = typo().bodySmall,
                        color = Ytm.TextSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }
    }
    val start = story
    if (start != null && look != null && data != null) RecapStory(look, data, start) { story = null }
}

@Composable
private fun Hero(
    data: StoryData,
    look: RecapLook?,
    turn: () -> Float,
    onStory: () -> Unit,
    onPlay: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(230.dp)) {
        if (look != null) {
            look.Art(StoryKind.Intro, turn)
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.55f), Color.Black))))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(data.title, style = typo().headlineMedium.copy(fontWeight = FontWeight.Bold), color = Color.White)
            Row(
                Modifier
                    .height(48.dp)
                    .clip(CircleShape)
                    .background(look?.accent ?: Color.White)
                    .clickable(role = Role.Button, onClick = if (look != null) onStory else onPlay)
                    .padding(horizontal = 22.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val ink = look?.onAccent ?: Color.Black
                Icon(SimpIcons.PlayArrow, contentDescription = null, tint = ink, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    stringResource(if (look != null) Res.string.ytm_recap_story else Res.string.ytm_recap_play),
                    style = typo().bodyLarge.copy(fontWeight = FontWeight.Medium),
                    color = ink,
                )
            }
        }
    }
}

@Composable
private fun Rank(number: Int) {
    Text(
        number.toString(),
        style = typo().bodyLarge.copy(fontWeight = FontWeight.Medium),
        color = Color.White,
        textAlign = TextAlign.Center,
        modifier = Modifier.width(28.dp),
    )
}

private fun artShape(round: Boolean): Shape = if (round) CircleShape else RoundedCornerShape(8.dp)

@Composable
private fun StoryCard(
    look: RecapLook,
    kind: StoryKind,
    turn: () -> Float,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .width(124.dp)
            .height(186.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onClick),
    ) {
        look.Art(kind, turn)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.6f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.75f))))
        Text(
            stringResource(kind.label),
            style = typo().bodyMedium.copy(fontWeight = FontWeight.Medium),
            color = Color.White,
            maxLines = 2,
            modifier = Modifier.align(Alignment.BottomStart).padding(10.dp),
        )
    }
}

@Composable
private fun EntryShelf(
    title: String,
    entries: List<RecapEntry>,
    timed: Boolean,
    round: Boolean,
    onOpen: (String) -> Unit,
) {
    Column {
        YtmShelfHeader(title = title)
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            items(entries) { entry ->
                val id = entry.id
                Column(
                    Modifier.width(120.dp).then(if (id != null) Modifier.clickable { onOpen(id) } else Modifier),
                    horizontalAlignment = if (round) Alignment.CenterHorizontally else Alignment.Start,
                ) {
                    Thumb(entry.artwork, 120.dp, artShape(round))
                    Spacer(Modifier.height(6.dp))
                    Text(entry.name, style = typo().bodyMedium.copy(fontWeight = FontWeight.Medium), color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(amountLabel(entry.plays, entry.minutes, timed), style = typo().bodyMedium, color = Ytm.TextSecondary, maxLines = 1)
                }
            }
        }
    }
}
