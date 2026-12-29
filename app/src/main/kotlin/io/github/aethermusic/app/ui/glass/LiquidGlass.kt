package io.github.aethermusic.app.ui.glass

import android.graphics.RenderEffect
import android.graphics.Shader
import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.concurrent.ConcurrentHashMap

object GlassTokens {
    val SpecularTopLeft = Color.White.copy(alpha = 0.22f)
    val SpecularMid = Color.White.copy(alpha = 0.10f)
    val SpecularBottomRight = Color.White.copy(alpha = 0.05f)
    val DefaultTint = Color(0xFF141824).copy(alpha = 0.62f)
    val ElevatedTint = Color(0xFF1B2030).copy(alpha = 0.72f)
    val SheenTop = Color.White.copy(alpha = 0.11f)
    val SheenBottom = Color.White.copy(alpha = 0.01f)

    private val cachedSpecularBrush: Brush = Brush.linearGradient(
        colors = listOf(SpecularTopLeft, SpecularMid, SpecularBottomRight),
        start = Offset.Zero,
        end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY),
    )

    private val cachedSheenBrush: Brush = Brush.verticalGradient(
        colors = listOf(SheenTop, SheenBottom),
    )

    fun specularBrush(): Brush = cachedSpecularBrush

    fun sheenBrush(): Brush = cachedSheenBrush

    val PressSpring = spring<Float>(
        dampingRatio = 0.72f,
        stiffness = Spring.StiffnessMediumLow,
    )
}

private val blurEffectCache = ConcurrentHashMap<Float, androidx.compose.ui.graphics.RenderEffect>()

/**
 * Applies hardware-accelerated backdrop blur on Android 12+ (API 31+), caching
 * RenderEffect instances per radius to eliminate redundant GPU shader allocations.
 */
fun Modifier.optionalGlassBlur(radiusPx: Float = 28f): Modifier {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        this.graphicsLayer {
            renderEffect = blurEffectCache.getOrPut(radiusPx) {
                RenderEffect
                    .createBlurEffect(radiusPx, radiusPx, Shader.TileMode.CLAMP)
                    .asComposeRenderEffect()
            }
        }
    } else {
        this
    }
}

/**
 * Reusable Liquid Glass container with Android 12+ backdrop blur layer,
 * translucent fallback on older Android releases, 1dp specular gradient border,
 * inner top sheen, and spring press feedback when clickable.
 */
@Composable
fun LiquidGlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    tint: Color = GlassTokens.DefaultTint,
    blurRadiusPx: Float = 24f,
    borderWidth: Dp = 1.dp,
    blurEnabled: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val useBlur = blurEnabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed = if (onClick != null) interactionSource.collectIsPressedAsState().value else false
    val scale by animateFloatAsState(
        targetValue = if (onClick != null && isPressed) 0.965f else 1f,
        animationSpec = GlassTokens.PressSpring,
        label = "liquid_glass_scale",
    )

    val fallbackAlpha = if (useBlur) tint.alpha else (tint.alpha + 0.14f).coerceAtMost(0.90f)
    val effectiveTint = tint.copy(alpha = fallbackAlpha)

    Box(
        modifier = modifier
            .then(
                if (onClick != null) {
                    Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                } else {
                    Modifier
                },
            )
            .clip(shape)
            .border(width = borderWidth, brush = GlassTokens.specularBrush(), shape = shape)
            .then(
                if (onClick != null) {
                    Modifier.clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        onClick = onClick,
                    )
                } else {
                    Modifier
                },
            ),
    ) {
        // Frosted backdrop layer: hardware RenderEffect blur reserved for floating chrome overlays.
        Box(
            modifier = Modifier
                .matchParentSize()
                .then(if (useBlur) Modifier.optionalGlassBlur(blurRadiusPx) else Modifier)
                .background(effectiveTint),
        )
        // Diagonal specular highlight sheen across the glass surface.
        Box(
            modifier = Modifier
                .matchParentSize()
                .background(GlassTokens.sheenBrush()),
        )
        content()
    }
}
