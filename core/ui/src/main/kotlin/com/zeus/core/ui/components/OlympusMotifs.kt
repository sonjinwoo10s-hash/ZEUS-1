package com.zeus.core.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.zeus.core.ui.R
import com.zeus.core.ui.theme.OlympusColors
import kotlin.math.sin

/**
 * In-app ZEUS logo composable rendering the uploaded brand emblem with an animated golden glow.
 */
@Composable
fun ZeusBrandEmblem(
    modifier: Modifier = Modifier,
    size: Dp = 88.dp,
    animateGlow: Boolean = true,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "zeus_glow")
    val glowAlpha by if (animateGlow) {
        infiniteTransition.animateFloat(
            initialValue = 0.35f,
            targetValue = 0.72f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse,
            ),
            label = "glow_alpha",
        )
    } else {
        remember { androidx.compose.runtime.mutableFloatStateOf(0.5f) }
    }

    val desc = stringResource(R.string.cd_zeus_brand_emblem)
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(size + 28.dp)
            .semantics { contentDescription = desc }
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            OlympusColors.GoldBright.copy(alpha = glowAlpha * 0.55f),
                            OlympusColors.GoldPrimary.copy(alpha = glowAlpha * 0.25f),
                            Color.Transparent,
                        ),
                    ),
                    radius = this.size.minDimension * 0.54f,
                )
            },
    ) {
        Image(
            painter = painterResource(id = R.drawable.zeus_emblem),
            contentDescription = desc,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(22.dp))
                .border(
                    width = 1.5.dp,
                    brush = OlympusColors.GoldGradient,
                    shape = RoundedCornerShape(22.dp),
                ),
        )
    }
}

/**
 * Subtle Olympian night sky starfield with radial obsidian-gold atmospheric depth.
 */
@Composable
fun OlympusStarfieldBackground(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val stars = remember {
        listOf(
            Triple(0.12f, 0.08f, 1.4f),
            Triple(0.31f, 0.04f, 1.0f),
            Triple(0.55f, 0.11f, 1.8f),
            Triple(0.78f, 0.06f, 1.2f),
            Triple(0.91f, 0.14f, 1.5f),
            Triple(0.18f, 0.22f, 1.1f),
            Triple(0.44f, 0.27f, 1.3f),
            Triple(0.69f, 0.21f, 1.6f),
            Triple(0.86f, 0.31f, 1.0f),
            Triple(0.08f, 0.39f, 1.5f),
            Triple(0.28f, 0.45f, 0.9f),
            Triple(0.62f, 0.42f, 1.4f),
            Triple(0.92f, 0.54f, 1.2f),
            Triple(0.14f, 0.67f, 1.1f),
            Triple(0.76f, 0.72f, 1.5f),
            Triple(0.37f, 0.84f, 1.0f),
            Triple(0.84f, 0.89f, 1.3f),
        )
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OlympusColors.Obsidian)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            OlympusColors.GoldPrimary.copy(alpha = 0.09f),
                            OlympusColors.LightningCyan.copy(alpha = 0.03f),
                            Color.Transparent,
                        ),
                        center = Offset(size.width * 0.5f, size.height * 0.14f),
                        radius = size.maxDimension * 0.65f,
                    ),
                )
                stars.forEachIndexed { idx, (rx, ry, r) ->
                    val alpha = if (idx % 3 == 0) 0.42f else 0.22f
                    val color = if (idx % 5 == 0) OlympusColors.GoldBright else OlympusColors.Marble
                    drawCircle(
                        color = color.copy(alpha = alpha),
                        radius = r.dp.toPx(),
                        center = Offset(size.width * rx, size.height * ry),
                    )
                }
            },
    ) {
        content()
    }
}

/**
 * Refined Olympian laurel-wreath section divider with central gold diamond crest.
 */
@Composable
fun LaurelWreathDivider(
    modifier: Modifier = Modifier,
    tint: Color = OlympusColors.GoldPrimary,
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(22.dp),
    ) {
        val midX = size.width / 2f
        val midY = size.height / 2f
        val lineColor = tint.copy(alpha = 0.35f)
        drawLine(
            color = lineColor,
            start = Offset(0f, midY),
            end = Offset(midX - 36.dp.toPx(), midY),
            strokeWidth = 1.dp.toPx(),
        )
        drawLine(
            color = lineColor,
            start = Offset(midX + 36.dp.toPx(), midY),
            end = Offset(size.width, midY),
            strokeWidth = 1.dp.toPx(),
        )

        // Left & right laurel leaves
        for (i in 1..4) {
            val offset = (8 + i * 6).dp.toPx()
            val leafSize = (4.5f - i * 0.4f).dp.toPx()
            drawOval(
                color = tint.copy(alpha = 0.85f),
                topLeft = Offset(midX - offset - leafSize, midY - leafSize * 0.7f),
                size = androidx.compose.ui.geometry.Size(leafSize * 1.4f, leafSize * 0.8f),
            )
            drawOval(
                color = tint.copy(alpha = 0.85f),
                topLeft = Offset(midX + offset - leafSize * 0.4f, midY - leafSize * 0.7f),
                size = androidx.compose.ui.geometry.Size(leafSize * 1.4f, leafSize * 0.8f),
            )
        }

        // Center diamond
        val d = 5.dp.toPx()
        val diamond = Path().apply {
            moveTo(midX, midY - d)
            lineTo(midX + d, midY)
            lineTo(midX, midY + d)
            lineTo(midX - d, midY)
            close()
        }
        drawPath(diamond, color = OlympusColors.GoldBright)
    }
}

/**
 * Subtle Greek key meander accent strip for top/bottom of featured hero cards.
 */
@Composable
fun GreekKeyBorder(
    modifier: Modifier = Modifier,
    color: Color = OlympusColors.GoldPrimary.copy(alpha = 0.45f),
) {
    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(10.dp),
    ) {
        val step = 12.dp.toPx()
        val h = size.height
        val count = (size.width / step).toInt().coerceAtLeast(1)
        val path = Path()
        for (i in 0 until count) {
            val x = i * step
            path.moveTo(x, h * 0.85f)
            path.lineTo(x + step * 0.75f, h * 0.85f)
            path.lineTo(x + step * 0.75f, h * 0.2f)
            path.lineTo(x + step * 0.25f, h * 0.2f)
            path.lineTo(x + step * 0.25f, h * 0.55f)
            path.lineTo(x + step * 0.5f, h * 0.55f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Square, join = StrokeJoin.Miter),
        )
    }
}

/**
 * Lightning-bolt progress track with animated cyan-to-gold energy tip.
 */
@Composable
fun LightningProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    indeterminate: Boolean = false,
) {
    val clamped by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 280f),
        label = "lightning_progress",
    )
    val pulse by rememberInfiniteTransition(label = "bolt_pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200), RepeatMode.Restart),
        label = "bolt_phase",
    )

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(4.dp)),
    ) {
        val w = size.width
        val h = size.height
        drawRect(color = OlympusColors.ObsidianElevated)

        val startFrac = if (indeterminate) (pulse * 0.7f) else 0f
        val endFrac = if (indeterminate) (startFrac + 0.3f).coerceAtMost(1f) else clamped
        val activeStart = w * startFrac
        val activeEnd = w * endFrac

        if (activeEnd > activeStart) {
            val boltPath = Path().apply {
                moveTo(activeStart, h * 0.5f)
                val segs = 12
                val span = activeEnd - activeStart
                for (i in 1..segs) {
                    val fx = activeStart + (span * i / segs)
                    val jitter = sin(i * 2.1 + pulse * 6.28).toFloat() * (h * 0.18f)
                    lineTo(fx, (h * 0.5f) + jitter)
                }
            }
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(OlympusColors.LightningCyan, OlympusColors.GoldBright),
                    startX = activeStart,
                    endX = activeEnd,
                ),
                topLeft = Offset(activeStart, 0f),
                size = androidx.compose.ui.geometry.Size(activeEnd - activeStart, h),
            )
            drawPath(
                path = boltPath,
                color = OlympusColors.Marble.copy(alpha = 0.55f),
                style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round),
            )
            drawCircle(
                color = OlympusColors.GoldBright,
                radius = h * 0.65f,
                center = Offset(activeEnd, h * 0.5f),
            )
        }
    }
}

@Composable
fun OlympusPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: @Composable (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    Button(
        onClick = {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            onClick()
        },
        enabled = enabled,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = OlympusColors.GoldPrimary,
            contentColor = OlympusColors.Obsidian,
            disabledContainerColor = OlympusColors.ObsidianElevated,
            disabledContentColor = OlympusColors.MarbleMuted,
        ),
        shape = MaterialTheme.shapes.medium,
        modifier = modifier.height(52.dp),
    ) {
        if (leadingIcon != null) {
            leadingIcon()
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
fun OlympusLoadingView(
    message: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        ZeusBrandEmblem(size = 64.dp, animateGlow = true)
        Spacer(Modifier.height(18.dp))
        LightningProgressBar(
            progress = 0.5f,
            indeterminate = true,
            modifier = Modifier.width(180.dp),
        )
        Spacer(Modifier.height(14.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = OlympusColors.MarbleMuted,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun OlympusEmptyView(
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.ObsidianSurface,
        border = BorderStroke(1.dp, OlympusColors.ObsidianBorder),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(OlympusColors.ObsidianElevated),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Bolt,
                    contentDescription = null,
                    tint = OlympusColors.GoldBright,
                    modifier = Modifier.size(30.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            LaurelWreathDivider()
            Spacer(Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = OlympusColors.Marble,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = OlympusColors.MarbleMuted,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(18.dp))
                OlympusPrimaryButton(text = actionLabel, onClick = onAction)
            }
        }
    }
}

@Composable
fun OlympusErrorView(
    message: String,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(20.dp),
        shape = MaterialTheme.shapes.large,
        color = OlympusColors.CrimsonSoft.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, OlympusColors.Crimson.copy(alpha = 0.7f)),
    ) {
        Column(
            modifier = Modifier.padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                imageVector = Icons.Rounded.Bolt,
                contentDescription = null,
                tint = OlympusColors.Crimson,
                modifier = Modifier.size(36.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = stringResource(R.string.error_title),
                style = MaterialTheme.typography.headlineMedium,
                color = OlympusColors.Marble,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = OlympusColors.MarbleMuted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(16.dp))
            OlympusPrimaryButton(
                text = stringResource(R.string.action_retry),
                onClick = onRetry,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                    )
                },
            )
        }
    }
}
