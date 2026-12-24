package com.maxrave.simpmusic.ui.screen.home.recap

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import kotlin.math.PI
import kotlin.math.sin
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

fun wave(
    turn: Float,
    cycles: Int = 1,
    phase: Float = 0f,
): Float = sin((turn * cycles + phase) * PI / 180).toFloat()

@Composable
fun Prop(
    art: DrawableResource,
    side: Dp,
    shown: Float,
    turn: () -> Float,
    modifier: Modifier = Modifier,
    tilt: Float = 0f,
    phase: Float = 0f,
) {
    Image(
        painterResource(art),
        contentDescription = null,
        modifier =
            modifier.size(side).graphicsLayer {
                val spin = turn()
                val grown = overshoot(shown)
                scaleX = grown
                scaleY = grown
                translationY = wave(spin, 2, phase) * size.height * 0.025f
                rotationZ = tilt + wave(spin, 1, phase) * 3f - (1 - shown) * 25f
            },
    )
}

fun overshoot(shown: Float): Float {
    val t = shown - 1
    return (1 + 2.7f * t * t * t + 1.7f * t * t).coerceAtLeast(0f)
}

fun Modifier.sheen(
    turn: () -> Float,
    strength: Float = 0.45f,
): Modifier =
    drawWithContent {
        drawContent()
        val sweep = (turn() * 2 % 360) / 360 * 2.6f - 0.8f
        val x = size.width * sweep
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = strength), Color.Transparent),
                Offset(x - size.width * 0.35f, 0f),
                Offset(x + size.width * 0.05f, size.height * 0.4f),
            ),
        )
    }

fun DrawScope.glow(
    at: Offset,
    radius: Float,
    color: Color,
) = drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), at, radius), radius, at)
