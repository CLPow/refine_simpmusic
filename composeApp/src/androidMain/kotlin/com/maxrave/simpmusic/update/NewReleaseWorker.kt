package com.maxrave.simpmusic.update

import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.maxrave.domain.manager.DataStoreManager
import com.maxrave.domain.repository.ArtistRepository
import com.maxrave.logger.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.lastOrNull
import org.jetbrains.compose.resources.getString
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import simpmusic.composeapp.generated.resources.Res
import simpmusic.composeapp.generated.resources.ytm_new_release_from
import simpmusic.composeapp.generated.resources.ytm_new_releases
import java.time.LocalDate
import java.util.concurrent.TimeUnit

private const val TAG = "NewReleaseWorker"
private const val WORK_NAME = "refine_new_releases"
private const val CHANNEL_ID = "new_releases"
private const val PREFS = "new_releases"
private const val ARTISTS_PER_RUN = 60
private const val ALERTS_PER_RUN = 5
private const val PAUSE_MS = 400L

class NewReleaseWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params),
    KoinComponent {
    private val dataStoreManager: DataStoreManager by inject()
    private val artistRepository: ArtistRepository by inject()

    override suspend fun doWork(): Result {
        if (dataStoreManager.getString(DataStoreManager.NEW_RELEASE_ALERTS).first() == DataStoreManager.FALSE) return Result.success()
        if (!NotificationManagerCompat.from(applicationContext).areNotificationsEnabled()) return Result.success()
        val prefs = applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = LocalDate.now()
        var alerts = 0
        artistRepository
            .getFollowedArtists()
            .first()
            .sortedBy { prefs.getLong("checked_${it.channelId}", 0L) }
            .take(ARTISTS_PER_RUN)
            .forEach { artist ->
                if (alerts >= ALERTS_PER_RUN) return@forEach
                val page =
                    try {
                        artistRepository.getArtistData(artist.channelId).lastOrNull()?.data
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Logger.w(TAG, "Release check failed: ${e.message}")
                        null
                    } ?: return@forEach
                val current =
                    page.albums?.results.orEmpty().map { Release(it.browseId, it.title, it.year) } +
                        page.singles?.results.orEmpty().map { Release(it.browseId, it.title, it.year) }
                val seen = prefs.getStringSet("seen_${artist.channelId}", null)?.toSet()
                val fresh = newReleases(current, seen, today.year, today.monthValue)
                val shown = fresh.take(ALERTS_PER_RUN - alerts)
                shown.forEach { notify(artist.name, it) }
                alerts += shown.size
                val waiting = (fresh - shown.toSet()).map { it.browseId }.toSet()
                prefs
                    .edit()
                    .putStringSet("seen_${artist.channelId}", seen.orEmpty() + current.map { it.browseId } - waiting)
                    .putLong("checked_${artist.channelId}", System.currentTimeMillis())
                    .apply()
                delay(PAUSE_MS)
            }
        return Result.success()
    }

    @SuppressLint("MissingPermission")
    private suspend fun notify(
        artist: String,
        release: Release,
    ) {
        val context = applicationContext
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, getString(Res.string.ytm_new_releases), NotificationManager.IMPORTANCE_DEFAULT),
        )
        val id = release.browseId.hashCode()
        val link =
            Uri
                .Builder()
                .scheme("simpmusic")
                .authority("album")
                .appendQueryParameter("id", release.browseId)
                .build()
        val open =
            PendingIntent.getActivity(
                context,
                id,
                Intent(Intent.ACTION_VIEW, link).setPackage(context.packageName),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        val icon =
            context.resources
                .getIdentifier("mono", "drawable", context.packageName)
                .takeIf { it != 0 } ?: android.R.drawable.stat_sys_download_done
        NotificationManagerCompat.from(context).notify(
            id,
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(icon)
                .setContentTitle(getString(Res.string.ytm_new_release_from, artist))
                .setContentText(release.title)
                .setContentIntent(open)
                .setAutoCancel(true)
                .build(),
        )
    }

    companion object {
        fun schedule(context: Context) {
            val request =
                PeriodicWorkRequestBuilder<NewReleaseWorker>(24, TimeUnit.HOURS)
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setInitialDelay(2, TimeUnit.HOURS)
                    .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}
