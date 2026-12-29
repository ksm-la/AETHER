package io.github.aethermusic.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class LogoStickSpec(
    val centerX: Float,   // In 108x108 logo viewport units
    val topY: Float,
    val width: Float,
    val height: Float,
    val startOffsetX: Float,
    val startOffsetY: Float,
    val startRotationDeg: Float,
    val startDelayMs: Long,
    val colors: List<Color>,
)

/**
 * Exact bar geometry from `res/drawable/ic_launcher_foreground.xml` (108x108 viewport).
 * Each stick flies in individually from a different direction and snaps together to form
 * the Aether glass-waveform logo.
 */
private val LOGO_STICKS = listOf(
    LogoStickSpec(
        centerX = 39.0f,
        topY = 49.0f,
        width = 5.6f,
        height = 10.0f,
        startOffsetX = -56f,
        startOffsetY = 8f,
        startRotationDeg = -28f,
        startDelayMs = 0L,
        colors = listOf(Color(0xFFE8F6FF), Color(0xC9B9E5FF)),
    ),
    LogoStickSpec(
        centerX = 48.5f,
        topY = 39.0f,
        width = 5.6f,
        height = 30.0f,
        startOffsetX = -18f,
        startOffsetY = -58f,
        startRotationDeg = 18f,
        startDelayMs = 140L,
        colors = listOf(Color(0xFFFFFFFF), Color(0xE8DDF2FF)),
    ),
    LogoStickSpec(
        centerX = 58.5f,
        topY = 34.0f,
        width = 6.2f,
        height = 40.0f,
        startOffsetX = 4f,
        startOffsetY = 64f,
        startRotationDeg = -10f,
        startDelayMs = 280L,
        colors = listOf(Color(0xFFFFFFFF), Color(0xFF7CD4FF)),
    ),
    LogoStickSpec(
        centerX = 68.5f,
        topY = 44.0f,
        width = 5.6f,
        height = 20.0f,
        startOffsetX = 58f,
        startOffsetY = -12f,
        startRotationDeg = 26f,
        startDelayMs = 420L,
        colors = listOf(Color(0xFFE8F8FF), Color(0xFFB7E7FF)),
    ),
)

@Composable
fun AetherLogoSplash(
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val stickProgress = remember { LOGO_STICKS.map { Animatable(0f) } }
    val frameStroke = remember { Animatable(0f) }
    val frameFill = remember { Animatable(0f) }
    val logoBounce = remember { Animatable(1f) }
    val ripple = remember { Animatable(0f) }
    val sheen = remember { Animatable(0f) }
    val titleAlpha = remember { Animatable(0f) }
    val titleOffsetY = remember { Animatable(18f) }
    val overlayAlpha = remember { Animatable(1f) }
    val overlayScale = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        coroutineScope {
            // Stage 1: Individual sticks swoop in one by one with spring overshoot.
            LOGO_STICKS.forEachIndexed { index, spec ->
                launch {
                    delay(spec.startDelayMs)
                    stickProgress[index].animateTo(
                        targetValue = 1f,
                        animationSpec = spring(
                            dampingRatio = 0.62f,
                            stiffness = Spring.StiffnessLow,
                        ),
                    )
                }
            }

            // Stage 2: Frosted glass squircle draws around the joined sticks.
            launch {
                delay(650L)
                frameStroke.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 560, easing = FastOutSlowInEasing),
                )
            }
            launch {
                delay(880L)
                frameFill.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 360, easing = LinearOutSlowInEasing),
                )
            }

            // Impact ripple + glass sheen sweep + harmonic pulse once logo locks together.
            launch {
                delay(980L)
                ripple.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 680, easing = FastOutSlowInEasing),
                )
            }
            launch {
                delay(980L)
                logoBounce.animateTo(1.07f, tween(130, easing = FastOutSlowInEasing))
                logoBounce.animateTo(
                    1f,
                    spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow),
                )
            }
            launch {
                delay(1030L)
                sheen.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 520, easing = FastOutSlowInEasing),
                )
            }

            // Stage 3: Wordmark reveal.
            launch {
                delay(1060L)
                titleAlpha.animateTo(1f, tween(420, easing = LinearOutSlowInEasing))
            }
            launch {
                delay(1060L)
                titleOffsetY.animateTo(0f, tween(460, easing = FastOutSlowInEasing))
            }
        }

        // Brief hold so user sees the completed glowing logo.
        delay(280L)

        // Stage 4: Seamless fade + subtle zoom reveal into the loaded app.
        coroutineScope {
            launch {
                overlayScale.animateTo(1.06f, tween(340, easing = FastOutSlowInEasing))
            }
            launch {
                overlayAlpha.animateTo(0f, tween(340, easing = FastOutSlowInEasing))
            }
        }
        onFinished()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                alpha = overlayAlpha.value
                scaleX = overlayScale.value
                scaleY = overlayScale.value
            }
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF111B2E), Color(0xFF070A12), Color(0xFF050609)),
                    radius = 900f,
                ),
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Canvas(
                modifier = Modifier
                    .size(184.dp)
                    .graphicsLayer {
                        scaleX = logoBounce.value
                        scaleY = logoBounce.value
                    },
            ) {
                val unit = size.width / 108f
                val cx = size.width / 2f
                val cy = size.height / 2f

                // Ambient glowing glass halo behind the assembled logo
                val glowStrength = (0.14f + 0.24f * frameFill.value)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF7CD4FF).copy(alpha = glowStrength),
                            Color(0x0006070B),
                        ),
                        center = Offset(cx, cy),
                        radius = 48f * unit,
                    ),
                    radius = 48f * unit,
                    center = Offset(cx, cy),
                )

                // Expanding shockwave ring when all sticks unite
                val rProg = ripple.value
                if (rProg > 0f && rProg < 1f) {
                    val ringRadius = (28f + 26f * rProg) * unit
                    drawCircle(
                        color = Color(0xFF7CD4FF).copy(alpha = (1f - rProg) * 0.55f),
                        radius = ringRadius,
                        center = Offset(cx, cy),
                        style = Stroke(width = (2.4f * (1f - rProg) + 0.5f) * unit),
                    )
                }

                // Squircle geometry matching ic_launcher_foreground.xml
                val sqRect = Rect(
                    left = 26f * unit,
                    top = 26f * unit,
                    right = 82f * unit,
                    bottom = 82f * unit,
                )
                val sqCorner = CornerRadius(10f * unit, 10f * unit)
                val squirclePath = Path().apply {
                    addRoundRect(RoundRect(rect = sqRect, cornerRadius = sqCorner))
                }

                // Frosted glass squircle fill fading in
                val fillAlpha = frameFill.value
                if (fillAlpha > 0f) {
                    drawPath(
                        path = squirclePath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0x38FFFFFF).copy(alpha = 0.22f * fillAlpha),
                                Color(0x0FFFFFFF).copy(alpha = 0.06f * fillAlpha),
                            ),
                            start = Offset(sqRect.left, sqRect.top),
                            end = Offset(sqRect.right, sqRect.bottom),
                        ),
                    )
                }

                // Squircle specular border tracing around the joined sticks
                val strokeProg = frameStroke.value
                if (strokeProg > 0f) {
                    val measure = PathMeasure().apply { setPath(squirclePath, false) }
                    val segmentPath = Path()
                    measure.getSegment(0f, measure.length * strokeProg, segmentPath, true)
                    drawPath(
                        path = segmentPath,
                        brush = Brush.linearGradient(
                            colors = listOf(
                                Color(0xCCFFFFFF),
                                Color(0xFF7CD4FF),
                                Color(0x44FFFFFF),
                            ),
                            start = Offset(sqRect.left, sqRect.top),
                            end = Offset(sqRect.right, sqRect.bottom),
                        ),
                        style = Stroke(width = 1.8f * unit, cap = StrokeCap.Round),
                    )
                }

                // Individual waveform sticks flying in and locking into place
                LOGO_STICKS.forEachIndexed { idx, spec ->
                    val rawP = stickProgress[idx].value
                    if (rawP <= 0.005f) return@forEachIndexed
                    val alphaP = rawP.coerceIn(0f, 1f)
                    val inv = 1f - rawP

                    val drawCenterX = (spec.centerX + spec.startOffsetX * inv) * unit
                    val drawCenterY = (spec.topY + spec.height / 2f + spec.startOffsetY * inv) * unit
                    val barW = spec.width * unit
                    val barH = spec.height * unit
                    val rotation = spec.startRotationDeg * inv
                    val scaleVal = (0.72f + 0.28f * rawP).coerceIn(0.6f, 1.15f)

                    val topLeft = Offset(drawCenterX - (barW * scaleVal) / 2f, drawCenterY - (barH * scaleVal) / 2f)
                    val barSize = Size(barW * scaleVal, barH * scaleVal)
                    val radius = (barW * scaleVal) / 2f

                    rotate(degrees = rotation, pivot = Offset(drawCenterX, drawCenterY)) {
                        // Subtle trailing glow behind each moving stick
                        drawRoundRect(
                            color = Color(0xFF7CD4FF).copy(alpha = 0.28f * alphaP),
                            topLeft = Offset(topLeft.x - 1.2f * unit, topLeft.y - 1.2f * unit),
                            size = Size(barSize.width + 2.4f * unit, barSize.height + 2.4f * unit),
                            cornerRadius = CornerRadius(radius + 1.2f * unit, radius + 1.2f * unit),
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = spec.colors.map { it.copy(alpha = it.alpha * alphaP) },
                                startY = topLeft.y,
                                endY = topLeft.y + barSize.height,
                            ),
                            topLeft = topLeft,
                            size = barSize,
                            cornerRadius = CornerRadius(radius, radius),
                        )
                    }
                }

                // Diagonal specular sheen sweeping across the completed frosted squircle
                val sh = sheen.value
                if (sh > 0f && sh < 1f) {
                    clipPath(squirclePath) {
                        val xStart = sqRect.left - 34f * unit + (sqRect.width + 68f * unit) * sh
                        drawRect(
                            brush = Brush.linearGradient(
                                colors = listOf(
                                    Color.Transparent,
                                    Color.White.copy(alpha = 0.28f),
                                    Color.Transparent,
                                ),
                                start = Offset(xStart, sqRect.top),
                                end = Offset(xStart + 22f * unit, sqRect.bottom),
                            ),
                            topLeft = Offset(xStart, sqRect.top),
                            size = Size(24f * unit, sqRect.height),
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.graphicsLayer {
                    alpha = titleAlpha.value
                    translationY = titleOffsetY.value
                },
            ) {
                Text(
                    text = "AETHER",
                    style = MaterialTheme.typography.headlineMedium.copy(
                        color = Color(0xFFF4F6FB),
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 7.sp,
                    ),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "MUSIC  •  VIDEO",
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFF7CD4FF).copy(alpha = 0.85f),
                        letterSpacing = 3.2.sp,
                    ),
                )
            }
        }
    }
}
