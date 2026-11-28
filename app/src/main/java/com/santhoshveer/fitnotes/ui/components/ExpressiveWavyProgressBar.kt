package com.santhoshveer.fitnotes.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.sin

@Composable
fun ExpressiveWavyProgressBar(
    modifier: Modifier = Modifier,
    progress: Float? = null,
    activeColor: Color = MaterialTheme.colorScheme.primary,
    trackColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
    height: Dp = 12.dp,
    contentDescriptionText: String = "Progress"
) {
    val isIndeterminate = progress == null
    val transition = rememberInfiniteTransition(label = "m3_wavy_progress")

    val wavePhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wave_phase"
    )

    val indeterminateSweep by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1450, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "indeterminate_sweep"
    )

    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "determinate_progress"
    )

    val wavePath = remember { Path() }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .semantics {
                this.contentDescription = contentDescriptionText
                this.progressBarRangeInfo = if (isIndeterminate) {
                    ProgressBarRangeInfo.Indeterminate
                } else {
                    ProgressBarRangeInfo(animatedProgress, 0f..1f)
                }
            }
    ) {
        val strokeWidth = (size.height * 0.34f).coerceAtLeast(3.dp.toPx())
        val centerY = size.height / 2f
        val amplitude = (size.height - strokeWidth) * 0.36f
        val wavelength = 24.dp.toPx().coerceAtLeast(18f)
        val padX = strokeWidth / 2f
        val usableWidth = (size.width - strokeWidth).coerceAtLeast(1f)

        drawLine(
            color = trackColor,
            start = Offset(padX, centerY),
            end = Offset(size.width - padX, centerY),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )

        val startFrac: Float
        val endFrac: Float
        if (isIndeterminate) {
            val head = (indeterminateSweep * 1.4f).coerceIn(0f, 1f)
            val tail = ((indeterminateSweep - 0.38f) * 1.4f).coerceIn(0f, 1f)
            startFrac = tail
            endFrac = head
        } else {
            startFrac = 0f
            endFrac = animatedProgress
        }

        val startX = padX + usableWidth * startFrac
        val endX = padX + usableWidth * endFrac
        if (endX - startX <= 1f) return@Canvas

        wavePath.reset()
        val segments = ((endX - startX) / 6f).toInt().coerceIn(8, 72)
        val step = (endX - startX) / segments
        for (i in 0..segments) {
            val x = startX + i * step
            val angle = ((x / wavelength) * 2.0 * PI).toFloat() - wavePhase
            val y = centerY + amplitude * sin(angle)
            if (i == 0) wavePath.moveTo(x, y) else wavePath.lineTo(x, y)
        }

        drawPath(
            path = wavePath,
            color = activeColor,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}
