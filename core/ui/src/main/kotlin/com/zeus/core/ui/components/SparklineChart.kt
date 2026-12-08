package com.zeus.core.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.zeus.core.ui.theme.OlympusColors

@Composable
fun SparklineChart(
    samplesBps: List<Long>,
    modifier: Modifier = Modifier,
    lineColor: Color = OlympusColors.LightningCyan,
    accentColor: Color = OlympusColors.GoldBright,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(54.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(OlympusColors.ObsidianElevated.copy(alpha = 0.7f)),
    ) {
        val pts = if (samplesBps.size >= 2) samplesBps else listOf(0L, samplesBps.firstOrNull() ?: 0L)
        val maxVal = (pts.maxOrNull() ?: 1L).coerceAtLeast(1024L).toFloat()
        val w = size.width
        val h = size.height
        val padY = 6.dp.toPx()
        val usableH = (h - padY * 2f).coerceAtLeast(4f)
        val stepX = w / (pts.size - 1).coerceAtLeast(1)

        val linePath = Path()
        val fillPath = Path()
        pts.forEachIndexed { idx, value ->
            val x = idx * stepX
            val frac = (value.toFloat() / maxVal).coerceIn(0f, 1f)
            val y = (h - padY) - (frac * usableH)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, h)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            if (idx == pts.lastIndex) {
                fillPath.lineTo(x, h)
                fillPath.close()
            }
        }

        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    lineColor.copy(alpha = 0.30f),
                    Color.Transparent,
                ),
            ),
        )
        drawPath(
            path = linePath,
            brush = Brush.horizontalGradient(listOf(lineColor, accentColor)),
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round),
        )
        val lastFrac = (pts.last().toFloat() / maxVal).coerceIn(0f, 1f)
        drawCircle(
            color = accentColor,
            radius = 3.5.dp.toPx(),
            center = Offset(w, (h - padY) - (lastFrac * usableH)),
        )
    }
}
