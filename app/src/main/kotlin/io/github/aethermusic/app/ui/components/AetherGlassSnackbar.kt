package io.github.aethermusic.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.glass.optionalGlassBlur
import io.github.aethermusic.app.ui.theme.AetherColors

/**
 * High-contrast, adaptive Liquid Glass SnackbarHost supporting both dark (black & gold)
 * and light themes with smooth slide/fade transitions and non-obstructing placement.
 */
@Composable
fun AetherGlassSnackbarHost(
    hostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    forceDark: Boolean = false,
) {
    val useDark = forceDark || isSystemInDarkTheme()

    SnackbarHost(
        hostState = hostState,
        modifier = modifier,
    ) { data: SnackbarData ->
        val msg = data.visuals.message
        val lower = msg.lowercase()
        val isError = lower.contains("fail") || lower.contains("error") ||
            lower.contains("unable") || lower.contains("couldn't")
        val isSuccess = lower.contains("saved") || lower.contains("synced") ||
            lower.contains("restored") || lower.contains("exported") ||
            lower.contains("created") || lower.contains("added") ||
            lower.contains("subscribed")

        val bgColor = if (useDark) {
            Color(0xF215120C) // Rich high-contrast black-gold glass
        } else {
            Color(0xF5FCF8F0) // Warm high-contrast frosted ivory glass
        }
        val textColor = if (useDark) Color(0xFFFFF8E8) else Color(0xFF1A150B)
        val actionColor = if (useDark) AetherColors.AccentGoldBright else Color(0xFF8A5E00)
        val borderColor = when {
            isError -> if (useDark) AetherColors.Danger.copy(alpha = 0.85f) else Color(0xFFC62828).copy(alpha = 0.80f)
            isSuccess -> if (useDark) AetherColors.AccentGoldBright.copy(alpha = 0.78f) else Color(0xFF9E6E08).copy(alpha = 0.78f)
            else -> if (useDark) AetherColors.AccentGold.copy(alpha = 0.65f) else Color(0xFFB37D0B).copy(alpha = 0.65f)
        }
        val iconTint = when {
            isError -> if (useDark) AetherColors.Danger else Color(0xFFC62828)
            isSuccess -> actionColor
            else -> actionColor
        }
        val iconVec = when {
            isError -> Icons.Rounded.ErrorOutline
            isSuccess -> Icons.Rounded.CheckCircle
            else -> Icons.Rounded.Info
        }

        val transitionState = androidx.compose.runtime.remember(data) {
            androidx.compose.animation.core.MutableTransitionState(false).apply {
                targetState = true
            }
        }

        AnimatedVisibility(
            visibleState = transitionState,
            enter = slideInVertically(
                initialOffsetY = { -it / 2 },
                animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
            ) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { -it / 2 }) + fadeOut(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .shadow(16.dp, RoundedCornerShape(18.dp), ambientColor = Color.Black, spotColor = borderColor)
                    .clip(RoundedCornerShape(18.dp))
                    .optionalGlassBlur(24f)
                    .background(bgColor)
                    .border(
                        width = 1.dp,
                        brush = Brush.linearGradient(
                            listOf(borderColor, borderColor.copy(alpha = 0.35f)),
                        ),
                        shape = RoundedCornerShape(18.dp),
                    )
                    .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = iconVec,
                    contentDescription = null,
                    tint = iconTint,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = textColor,
                        fontWeight = FontWeight.Medium,
                    ),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                data.visuals.actionLabel?.let { label ->
                    TextButton(onClick = { data.performAction() }) {
                        Text(
                            text = label,
                            color = actionColor,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                IconButton(
                    onClick = { data.dismiss() },
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss notification",
                        tint = textColor.copy(alpha = 0.75f),
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}
