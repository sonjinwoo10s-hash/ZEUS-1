package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.zeus.core.ui.R
import com.zeus.core.ui.components.GreekKeyBorder
import com.zeus.core.ui.components.LaurelWreathDivider
import com.zeus.core.ui.components.OlympusPrimaryButton
import com.zeus.core.ui.components.OlympusStarfieldBackground
import com.zeus.core.ui.components.ZeusBrandEmblem
import com.zeus.core.ui.theme.OlympusColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ZeusSplashScreen(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scale = remember { Animatable(0.75f) }
    var showTitle by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow,
            ),
        )
        showTitle = true
        delay(850L)
        onFinished()
    }

    OlympusStarfieldBackground(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding(),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width * 0.5f
                val bolt = Path().apply {
                    moveTo(cx + 22.dp.toPx(), size.height * 0.12f)
                    lineTo(cx - 18.dp.toPx(), size.height * 0.34f)
                    lineTo(cx + 8.dp.toPx(), size.height * 0.34f)
                    lineTo(cx - 16.dp.toPx(), size.height * 0.52f)
                }
                drawPath(
                    path = bolt,
                    color = OlympusColors.LightningCyan.copy(alpha = 0.16f),
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(24.dp),
            ) {
                Box(
                    modifier = Modifier.graphicsLayer {
                        scaleX = scale.value
                        scaleY = scale.value
                    },
                ) {
                    ZeusBrandEmblem(size = 118.dp, animateGlow = true)
                }
                Spacer(Modifier.height(22.dp))
                AnimatedVisibility(
                    visible = showTitle,
                    enter = fadeIn(tween(420)),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.displayLarge,
                            color = OlympusColors.GoldBright,
                        )
                        Spacer(Modifier.height(8.dp))
                        LaurelWreathDivider(modifier = Modifier.padding(horizontal = 32.dp))
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.home_subtitle),
                            style = MaterialTheme.typography.bodyLarge,
                            color = OlympusColors.MarbleMuted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ZeusOnboardingScreen(
    onComplete: (activateSandbox: Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(pageCount = { 3 })
    val scope = rememberCoroutineScope()

    val slides = listOf(
        Triple(
            Icons.Rounded.CloudDone,
            stringResource(R.string.onboard_title_1),
            stringResource(R.string.onboard_body_1),
        ),
        Triple(
            Icons.Rounded.Bolt,
            stringResource(R.string.onboard_title_2),
            stringResource(R.string.onboard_body_2),
        ),
        Triple(
            Icons.Rounded.PlayCircle,
            stringResource(R.string.onboard_title_3),
            stringResource(R.string.onboard_body_3),
        ),
    )

    OlympusStarfieldBackground(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
            ) {
                TextButton(
                    onClick = { onComplete(true) },
                    modifier = Modifier.testTag("onboarding_skip_button"),
                ) {
                    Text(
                        text = stringResource(R.string.action_skip),
                        color = OlympusColors.MarbleMuted,
                    )
                }
            }

            HorizontalPager(
                state = pagerState,
                modifier = Modifier.weight(1f),
            ) { page ->
                val (icon, title, body) = slides[page]
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = OlympusColors.ObsidianSurface,
                    border = BorderStroke(1.dp, OlympusColors.GoldPrimary.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(28.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        GreekKeyBorder()
                        Spacer(Modifier.height(24.dp))
                        if (page == 0) {
                            ZeusBrandEmblem(size = 92.dp, animateGlow = true)
                        } else {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = OlympusColors.LightningCyan,
                                modifier = Modifier.size(72.dp),
                            )
                        }
                        Spacer(Modifier.height(22.dp))
                        LaurelWreathDivider()
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = title,
                            style = MaterialTheme.typography.headlineLarge,
                            color = OlympusColors.GoldBright,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text(
                            text = body,
                            style = MaterialTheme.typography.bodyLarge,
                            color = OlympusColors.MarbleMuted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(24.dp))
                        GreekKeyBorder()
                    }
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 16.dp),
            ) {
                repeat(3) { idx ->
                    val active = pagerState.currentPage == idx
                    Surface(
                        color = if (active) OlympusColors.GoldBright else OlympusColors.ObsidianBorder,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.size(width = if (active) 24.dp else 8.dp, height = 8.dp),
                    ) {}
                }
            }

            OlympusPrimaryButton(
                text = if (pagerState.currentPage < 2) {
                    stringResource(R.string.action_continue)
                } else {
                    stringResource(R.string.action_get_started)
                },
                onClick = {
                    if (pagerState.currentPage < 2) {
                        scope.launch { pagerState.animateScrollToPage(pagerState.currentPage + 1) }
                    } else {
                        onComplete(true)
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("onboarding_next_button"),
            )
            Spacer(Modifier.height(10.dp))
        }
    }
}
