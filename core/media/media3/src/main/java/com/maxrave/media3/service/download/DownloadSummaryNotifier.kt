package com.maxrave.media3.service.download

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.media3.common.util.NotificationUtil
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.offline.Download
import androidx.media3.exoplayer.offline.DownloadManager
import androidx.media3.exoplayer.offline.DownloadRequest
import androidx.media3.exoplayer.offline.DownloadService
import com.maxrave.domain.mediaservice.handler.DownloadHandler
import com.maxrave.logger.Logger
import com.maxrave.media3.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.get

@UnstableApi
internal class DownloadSummaryNotifier(
    private val context: Context,
) : DownloadManager.Listener {
    private val batch = DownloadBatch()

    override fun onDownloadChanged(
        downloadManager: DownloadManager,
        download: Download,
        finalException: Exception?,
    ) {
        when (download.state) {
            Download.STATE_COMPLETED -> batch.completed(download.request.id)
            Download.STATE_FAILED -> batch.failed(download.request.id)
        }
    }

    override fun onDownloadRemoved(
        downloadManager: DownloadManager,
        download: Download,
    ) = batch.removed(download.request.id)

    override fun onDownloadsPausedChanged(
        downloadManager: DownloadManager,
        downloadsPaused: Boolean,
    ) {
        if (downloadsPaused) downloadManager.resumeDownloads()
    }

    override fun onIdle(downloadManager: DownloadManager) {
        if (downloadManager.currentDownloads.isNotEmpty()) return
        batch.take()?.let(::show)
    }

    private fun show(summary: DownloadBatch.Summary) {
        val resources = context.resources
        val finished = resources.getQuantityString(R.plurals.n_downloaded, summary.finished, summary.finished)
        val builder =
            NotificationCompat
                .Builder(context, MusicDownloadService.CHANNEL_ID)
                .setAutoCancel(true)
                .setContentIntent(
                    context.packageManager.getLaunchIntentForPackage(context.packageName)?.let {
                        PendingIntent.getActivity(context, NOTIFICATION_ID, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
                    },
                )
        if (summary.failed == 0) {
            builder.setSmallIcon(R.drawable.baseline_downloaded).setContentTitle(finished)
        } else {
            builder
                .setSmallIcon(R.drawable.baseline_error_outline_24)
                .setContentTitle(resources.getQuantityString(R.plurals.n_not_downloaded, summary.failed, summary.failed))
                .addAction(
                    0,
                    context.getString(R.string.retry_downloads),
                    PendingIntent.getBroadcast(
                        context,
                        NOTIFICATION_ID,
                        Intent(context, RetryDownloadsReceiver::class.java),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    ),
                )
            if (summary.finished > 0) builder.setContentText(finished)
        }
        NotificationUtil.setNotification(context, NOTIFICATION_ID, builder.build())
    }

    companion object {
        const val NOTIFICATION_ID = MusicDownloadService.NOTIFICATION_ID + 1
    }
}

@UnstableApi
internal class RetryDownloadsReceiver :
    BroadcastReceiver(),
    KoinComponent {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        val pending = goAsync()
        NotificationUtil.setNotification(context, DownloadSummaryNotifier.NOTIFICATION_ID, null)
        CoroutineScope(Dispatchers.IO).launch {
            try {
                failedRequests(get<DownloadHandler>()).forEach {
                    DownloadService.sendAddDownload(context, MusicDownloadService::class.java, it, true)
                }
            } catch (e: Exception) {
                Logger.w("Downloads", "Retry failed: ${e.message}")
            } finally {
                pending.finish()
            }
        }
    }

    private fun failedRequests(handler: DownloadHandler): List<DownloadRequest> =
        (handler as DownloadUtils).downloadManager.downloadIndex.getDownloads(Download.STATE_FAILED).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.download.request) }
        }
}
