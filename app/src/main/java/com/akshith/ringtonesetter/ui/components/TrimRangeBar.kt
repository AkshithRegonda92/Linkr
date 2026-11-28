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
 * A purely visual bar that shows which portion of the audio track is selected,
 * plus an optional live playhead when previewing.
 */
@Composable
fun TrimRangeBar(
    durationMs: Float,
    startMs: Float,
    endMs: Float,
    isPlaying: Boolean = false,
    currentPositionMs: Float? = null,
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

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(trackHeight + 8.dp)
    ) {
        val h      = trackHeight.toPx()
        val w      = size.width
        val r      = CornerRadius(h / 2f)
        val trackY = 0f

        // 1. Background track
        drawRoundRect(
            color        = surfaceVariant,
            topLeft      = Offset(0f, trackY),
            size         = Size(w, h),
            cornerRadius = r
        )

        // 2. Selected region
        val selStart = startFrac * w
        val selEnd   = endFrac   * w
        val selWidth = selEnd - selStart

        if (selWidth > 0f) {
            drawRect(
                brush   = Brush.horizontalGradient(
                    colors = listOf(
                        if (isPlaying) tertiary else primary,
                        if (isPlaying) tertiary.copy(alpha = 0.75f) else primaryContainer
                    ),
                    startX = selStart,
                    endX   = selEnd
                ),
                topLeft = Offset(selStart, trackY),
                size    = Size(selWidth, h)
            )

            if (startFrac < 0.01f) {
                drawRoundRect(
                    color        = if (isPlaying) tertiary else primary,
                    topLeft      = Offset(0f, trackY),
                    size         = Size(h, h),
                    cornerRadius = r
                )
            }
            if (endFrac > 0.99f) {
                drawRoundRect(
                    color        = if (isPlaying) tertiary.copy(alpha = 0.75f) else primaryContainer,
                    topLeft      = Offset(w - h, trackY),
                    size         = Size(h, h),
                    cornerRadius = r
                )
            }
        }

        // 3. Handle tick marks
        val tickWidth   = 2.dp.toPx()
        val tickHeight  = 6.dp.toPx()
        val tickY       = h + 2.dp.toPx()
        val activeColor = if (isPlaying) tertiary else primary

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

        // 4. Live playhead marker when previewing / paused
        if (currentPositionMs != null) {
            val playFrac = (currentPositionMs / durationMs).coerceIn(0f, 1f)
            val playX = playFrac * w
            val headW = 3.dp.toPx()
            drawRoundRect(
                color        = onSurface,
                topLeft      = Offset(playX - headW / 2f, -1.dp.toPx()),
                size         = Size(headW, h + 2.dp.toPx()),
                cornerRadius = CornerRadius(headW / 2f)
            )
        }
    }
}
