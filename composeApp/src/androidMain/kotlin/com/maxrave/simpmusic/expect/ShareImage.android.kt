package com.maxrave.simpmusic.expect

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.core.content.FileProvider
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.expect.ui.toByteArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform.getKoin
import java.io.File

private const val TAG = "ShareImage"

actual suspend fun shareImage(
    image: ImageBitmap,
    name: String,
): Boolean =
    runCatching {
        val context: Context = getKoin().get()
        val uri =
            withContext(Dispatchers.IO) {
                val folder = File(context.cacheDir, "shared").apply { mkdirs() }
                val file = File(folder, "$name.png").apply { writeBytes(checkNotNull(image.toByteArray())) }
                FileProvider.getUriForFile(context, "${context.packageName}.FileProvider", file)
            }
        val send =
            Intent(Intent.ACTION_SEND)
                .setType("image/png")
                .putExtra(Intent.EXTRA_STREAM, uri)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(null, uri)
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }.onFailure { Logger.w(TAG, "Could not share the picture: ${it.message}") }.isSuccess
