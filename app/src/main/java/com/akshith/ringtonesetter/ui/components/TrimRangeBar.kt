package com.akshith.ringtonesetter.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Visualizes the audio track as a real amplitude waveform (when [amplitudes] is available)
 * or a clean progress bar fallback, highlighting the selected trim range and live playhead.
 */
@Composable
fun TrimRangeBar(
    durationMs: Float,
    startMs: Float,
    endMs: Float,
    isPlaying: Boolean = false,
    currentPositionMs: Float? = null,
    amplitudes: List<Float> = emptyList(),
    modifier: Modifier = Modifier,
    trackHeight: Dp = 10.dp,
) {
    if (durationMs <= 0f) return

    val primary          = MaterialTheme.colorScheme.primary
    val primaryContainer = MaterialTheme.colorScheme.primaryContainer
    val surfaceVariant   = MaterialTheme.colorScheme.surfaceVariant
    val tertiary         = MaterialTheme.colorScheme.tertiary
    val onSurface        = MaterialTheme.colorScheme.onSurface

    val startFrac by animateFloatAsState(
        targetValue = (startMs / durationMs).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 80),
        label = "startFrac"
    )
    val endFrac by animateFloatAsState(
        targetValue = (endMs / durationMs).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 80),
        label = "endFrac"
    )

    val hasWaveform = amplitudes.isNotEmpty()
    val visualHeight = if (hasWaveform) 46.dp else trackHeight

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(visualHeight + 8.dp)
    ) {
        val h      = visualHeight.toPx()
        val w      = size.width
        val activeColor = if (isPlaying) tertiary else primary

        if (hasWaveform) {
            val count = amplitudes.size
            val slotW = w / count
            val barW  = (slotW * 0.62f).coerceAtLeast(2.dp.toPx())
            val barCorner = CornerRadius(barW / 2f)

            for (i in 0 until count) {
                val centerFrac = (i + 0.5f) / count
                val inRange = centerFrac in startFrac..endFrac
                val amp = amplitudes[i].coerceIn(0.12f, 1f)
                val barH = (h * amp).coerceAtLeast(4.dp.toPx())
                val topY = (h - barH) / 2f
                val leftX = i * slotW + (slotW - barW) / 2f

                drawRoundRect(
                    color        = if (inRange) activeColor else surfaceVariant,
                    topLeft      = Offset(leftX, topY),
                    size         = Size(barW, barH),
                    cornerRadius = barCorner
                )
            }
        } else {
            val r = CornerRadius(h / 2f)
            drawRoundRect(
                color        = surfaceVariant,
                topLeft      = Offset(0f, 0f),
                size         = Size(w, h),
                cornerRadius = r
            )

            val selStart = startFrac * w
            val selEnd   = endFrac   * w
            val selWidth = selEnd - selStart

            if (selWidth > 0f) {
                drawRect(
                    brush   = Brush.horizontalGradient(
                        colors = listOf(
                            activeColor,
                            if (isPlaying) tertiary.copy(alpha = 0.75f) else primaryContainer
                        ),
                        startX = selStart,
                        endX   = selEnd
                    ),
                    topLeft = Offset(selStart, 0f),
                    size    = Size(selWidth, h)
                )
            }
        }

        // Selection boundary ticks
        val selStart = startFrac * w
        val selEnd   = endFrac * w
        val tickWidth  = 2.dp.toPx()
        val tickHeight = 6.dp.toPx()
        val tickY      = h + 2.dp.toPx()

        drawRoundRect(
            color        = activeColor,
            topLeft      = Offset(selStart - tickWidth / 2f, tickY),
            size         = Size(tickWidth, tickHeight),
            cornerRadius = CornerRadius(tickWidth / 2f)
        )
        drawRoundRect(
            color        = activeColor,
            topLeft      = Offset(selEnd - tickWidth / 2f, tickY),
            size         = Size(tickWidth, tickHeight),
            cornerRadius = CornerRadius(tickWidth / 2f)
        )

        // Live playhead marker when previewing / paused
        if (currentPositionMs != null) {
            val playFrac = (currentPositionMs / durationMs).coerceIn(0f, 1f)
            val playX = playFrac * w
            val headW = 3.dp.toPx()
            drawRoundRect(
                color        = onSurface,
                topLeft      = Offset(playX - headW / 2f, 0f),
                size         = Size(headW, h),
                cornerRadius = CornerRadius(headW / 2f)
            )
        }
    }
}
