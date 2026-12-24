package com.maxrave.simpmusic.ui.screen.home.recap

import simpmusic.composeapp.generated.resources.ytm_recap_times
import org.jetbrains.compose.resources.stringResource
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.maxrave.domain.data.model.recap.Recap
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.ytm_recap_days
import simpmusic.composeapp.generated.resources.ytm_recap_days_title
import simpmusic.composeapp.generated.resources.ytm_recap_listened
import simpmusic.composeapp.generated.resources.ytm_recap_minutes
import simpmusic.composeapp.generated.resources.ytm_recap_played
import simpmusic.composeapp.generated.resources.ytm_recap_plays
import simpmusic.composeapp.generated.resources.ytm_recap_songs
import simpmusic.composeapp.generated.resources.ytm_recap_story
import simpmusic.composeapp.generated.resources.ytm_recap_summary_title
import simpmusic.composeapp.generated.resources.ytm_recap_top_album
import simpmusic.composeapp.generated.resources.ytm_recap_top_artist
import simpmusic.composeapp.generated.resources.ytm_recap_top_artists
import simpmusic.composeapp.generated.resources.ytm_recap_top_song
import simpmusic.composeapp.generated.resources.ytm_recap_top_songs

enum class StoryKind(
    val label: StringResource,
    val hasCard: Boolean = true,
) {
    Intro(Res.string.ytm_recap_story),
    Time(Res.string.ytm_recap_listened, hasCard = false),
    TopSong(Res.string.ytm_recap_top_song, hasCard = false),
    TopSongs(Res.string.ytm_recap_top_songs),
    TopArtist(Res.string.ytm_recap_top_artist, hasCard = false),
    Days(Res.string.ytm_recap_days_title, hasCard = false),
    TopArtists(Res.string.ytm_recap_top_artists),
    TopAlbum(Res.string.ytm_recap_top_album),
    Summary(Res.string.ytm_recap_summary_title),
}

class StoryData(
    val name: String,
    val title: String,
    val recap: Recap,
    val timed: Boolean,
    val months: List<LocalDate>,
) {
    val listened: Set<Long> = recap.days.toSet()

    val daysShown: Int =
        months.sumOf { month -> (0 until month.daysInMonth()).count { month.toEpochDays().toLong() + it in listened } }

    val kinds: List<StoryKind> =
        StoryKind.entries.filter { kind ->
            when (kind) {
                StoryKind.TopArtist, StoryKind.TopArtists -> recap.artists.isNotEmpty()
                StoryKind.TopAlbum -> recap.albums.isNotEmpty()
                StoryKind.Days -> timed && daysShown > 0
                else -> true
            }
        }
}

/**
 * One year's artwork. A look belongs to a single year and is never used for another.
 */
interface RecapLook {
    val year: Int
    val chrome: Color
    val accent: Color
    val onAccent: Color

    @Composable
    fun Art(
        kind: StoryKind,
        turn: () -> Float,
    )

    @Composable
    fun Page(
        kind: StoryKind,
        data: StoryData,
        shown: Float,
        turn: () -> Float,
    )
}

private val looks = listOf(RecordShopLook, NightSkyLook)

fun recapLook(year: Int): RecapLook? = looks.firstOrNull { it.year == year }

fun LocalDate.daysInMonth(): Int {
    val next = if (month.ordinal == 11) LocalDate(year + 1, 1, 1) else LocalDate(year, month.ordinal + 2, 1)
    return (next.toEpochDays() - toEpochDays()).toInt()
}

fun grouped(number: Long): String =
    number
        .toString()
        .reversed()
        .chunked(3)
        .joinToString(",")
        .reversed()

@Composable
fun daysLabel(days: Int): String = pluralStringResource(Res.plurals.ytm_recap_days, days, grouped(days.toLong()))

@Composable
fun songsLabel(songs: Int): String = pluralStringResource(Res.plurals.ytm_recap_songs, songs, grouped(songs.toLong()))

@Composable
fun amountLabel(
    plays: Long,
    minutes: Long,
    timed: Boolean,
): String =
    if (timed && minutes > 0) {
        pluralStringResource(Res.plurals.ytm_recap_minutes, minutes.toInt(), grouped(minutes))
    } else {
        pluralStringResource(Res.plurals.ytm_recap_plays, plays.toInt(), grouped(plays))
    }

val StoryData.showsMinutes: Boolean get() = timed && recap.minutes > 0

val StoryData.headline: StringResource
    get() = if (showsMinutes) Res.string.ytm_recap_listened else Res.string.ytm_recap_played

@Composable
fun StoryData.unit(): String =
    if (showsMinutes) {
        pluralStringResource(Res.plurals.ytm_recap_minutes, recap.minutes.toInt(), "").trim()
    } else {
        stringResource(Res.string.ytm_recap_times)
    }
