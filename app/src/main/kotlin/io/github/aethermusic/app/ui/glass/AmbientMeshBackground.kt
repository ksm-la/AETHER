package io.github.aethermusic.app.ui.glass

import android.content.Context
import android.graphics.Bitmap
import android.util.LruCache
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.palette.graphics.Palette
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import io.github.aethermusic.app.ui.theme.AetherColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Immutable
data class AmbientPalette(
    val primary: Color = Color(0xFF1F4B66),
    val secondary: Color = Color(0xFF1E3247),
    val accent: Color = AetherColors.AccentIce,
)

private val paletteCache = LruCache<String, AmbientPalette>(20)

fun clearAmbientPaletteCache() {
    paletteCache.evictAll()
}

@Composable
fun rememberAmbientPalette(artworkUrl: String?): AmbientPalette {
    val context = LocalContext.current
    var extracted by remember { mutableStateOf(AmbientPalette()) }

    LaunchedEffect(artworkUrl) {
        if (artworkUrl.isNullOrBlank()) {
            extracted = AmbientPalette()
            return@LaunchedEffect
        }
        paletteCache.get(artworkUrl)?.let { cached ->
            extracted = cached
            return@LaunchedEffect
        }
        val computed = extractPaletteFromArtwork(context, artworkUrl)
        paletteCache.put(artworkUrl, computed)
        extracted = computed
    }

    val animSpec = tween<Color>(durationMillis = 800)
    val primary by animateColorAsState(extracted.primary, animSpec, label = "mesh_primary")
    val secondary by animateColorAsState(extracted.secondary, animSpec, label = "mesh_secondary")
    val accent by animateColorAsState(extracted.accent, animSpec, label = "mesh_accent")
    return AmbientPalette(primary = primary, secondary = secondary, accent = accent)
}

private suspend fun extractPaletteFromArtwork(
    context: Context,
    url: String,
): AmbientPalette = withContext(Dispatchers.IO) {
    runCatching {
        // Reuse Coil's shared singleton loader to prevent leaking OkHttp pools/caches per track.
        val loader = SingletonImageLoader.get(context.applicationContext)
        val request = ImageRequest.Builder(context.applicationContext)
            .data(url)
            .size(64)
            .allowHardware(false)
            .build()
        val drawable = loader.execute(request).image ?: return@runCatching AmbientPalette()
        val bitmap: Bitmap = drawable.toBitmap()
        val palette = Palette.from(bitmap).maximumColorCount(6).generate()
        val dominant = palette.getDominantColor(0xFF1F4B66.toInt())
        val vibrant = palette.getVibrantColor(palette.getMutedColor(dominant))
        val darkMuted = palette.getDarkMutedColor(0xFF121826.toInt())
        AmbientPalette(
            primary = Color(dominant),
            secondary = Color(darkMuted),
            accent = Color(vibrant),
        )
    }.getOrDefault(AmbientPalette())
}

/**
 * Smooth breathing radial mesh gradient driven by extracted album-art Palette colors.
 * Automatically pauses its animation when backgrounded, occluded, in fullscreen, or in PiP
 * to minimize GPU/battery draw while preserving the full Liquid Glass look.
 */
@Composable
fun AmbientMeshBackground(
    palette: AmbientPalette,
    modifier: Modifier = Modifier,
    intensity: Float = 0.55f,
    animate: Boolean = true,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    var isStarted by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            isStarted = when (event) {
                Lifecycle.Event.ON_START, Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_STOP, Lifecycle.Event.ON_PAUSE -> false
                else -> isStarted
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val phase = if (animate && isStarted) {
        val transition = rememberInfiniteTransition(label = "ambient_mesh")
        transition.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 28_000, easing = LinearEasing),
                repeatMode = RepeatMode.Restart,
            ),
            label = "mesh_phase",
        ).value
    } else {
        0.6f
    }

    Canvas(modifier = modifier.fillMaxSize()) {
        drawRect(color = AetherColors.Void)

        val w = size.width
        val h = size.height

        val orb1 = Offset(
            x = w * (0.28f + 0.14f * cos(phase)),
            y = h * (0.22f + 0.10f * sin(phase)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.primary.copy(alpha = intensity * 0.85f),
                    Color.Transparent,
                ),
                center = orb1,
                radius = w * 0.90f,
            ),
            radius = w * 0.90f,
            center = orb1,
        )

        val orb2 = Offset(
            x = w * (0.76f + 0.12f * sin(phase * 0.85f)),
            y = h * (0.46f + 0.12f * cos(phase * 0.7f)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.accent.copy(alpha = intensity * 0.42f),
                    Color.Transparent,
                ),
                center = orb2,
                radius = w * 0.80f,
            ),
            radius = w * 0.80f,
            center = orb2,
        )

        val orb3 = Offset(
            x = w * (0.38f + 0.15f * sin(phase + 1.4f)),
            y = h * (0.80f + 0.08f * cos(phase + 0.9f)),
        )
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(
                    palette.secondary.copy(alpha = intensity * 0.75f),
                    Color.Transparent,
                ),
                center = orb3,
                radius = w * 0.86f,
            ),
            radius = w * 0.86f,
            center = orb3,
        )

        // Subtle dark vignette to keep foreground glass readable.
        drawRect(
            brush = Brush.verticalGradient(
                colors = listOf(
                    Color.Black.copy(alpha = 0.20f),
                    Color.Black.copy(alpha = 0.45f),
                    Color.Black.copy(alpha = 0.78f),
                ),
            ),
        )
    }
}
