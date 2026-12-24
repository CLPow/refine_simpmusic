package com.maxrave.simpmusic.expect

import androidx.compose.ui.graphics.ImageBitmap

expect suspend fun shareImage(
    image: ImageBitmap,
    name: String,
): Boolean
