package com.maxrave.simpmusic.ui.icon

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private val fastRewind by lazy {
    ImageVector
        .Builder(name = "FastRewind", defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
        .apply {
            path(stroke = SolidColor(Color.Black), strokeLineWidth = 2f, strokeLineJoin = StrokeJoin.Round) {
                moveTo(11f, 7f)
                lineTo(3f, 12f)
                lineTo(11f, 17f)
                close()
                moveTo(21f, 7f)
                lineTo(13f, 12f)
                lineTo(21f, 17f)
                close()
            }
        }.build()
}

@Suppress("UnusedReceiverParameter")
val SimpIcons.FastRewind: ImageVector
    get() = fastRewind
