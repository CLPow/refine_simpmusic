package com.maxrave.simpmusic.expect

import androidx.compose.ui.graphics.ImageBitmap
import com.maxrave.logger.Logger
import com.maxrave.simpmusic.expect.ui.toByteArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.awt.Desktop
import java.io.File

private const val TAG = "ShareImage"
private const val ALBUM = "Refine Music"

actual suspend fun shareImage(
    image: ImageBitmap,
    name: String,
): Boolean =
    withContext(Dispatchers.IO) {
        runCatching {
            val folder = File(System.getProperty("user.home"), "Pictures/$ALBUM").apply { mkdirs() }
            File(folder, "$name.png").writeBytes(checkNotNull(image.toByteArray()))
            Desktop.getDesktop().open(folder)
        }.onFailure { Logger.w(TAG, "Could not save the picture: ${it.message}") }.isSuccess
    }
