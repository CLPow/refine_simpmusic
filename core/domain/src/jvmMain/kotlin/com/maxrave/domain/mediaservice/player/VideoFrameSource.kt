package com.maxrave.domain.mediaservice.player

import kotlinx.coroutines.flow.StateFlow
import java.awt.image.BufferedImage

interface VideoFrames {
    val frames: StateFlow<BufferedImage?>

    fun setTargetSize(
        width: Int,
        height: Int,
    )
}

interface VideoFrameSource {
    val currentVideoFrames: StateFlow<VideoFrames?>
}
