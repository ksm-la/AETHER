package io.github.aethermusic.app.ui.glass

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.innertube.model.AppContentMode
import io.github.aethermusic.player.PlaybackMediaMode

/**
 * Animated floating Liquid Glass segmented pill switcher for `Music` | `Video` app modes.
 */
@Composable
fun ModeSwitcherPill(
    selectedMode: AppContentMode,
    accentColor: Color,
    onSelect: (AppContentMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSegmentedPill(
        leftLabel = "Music",
        leftIcon = Icons.Rounded.MusicNote,
        rightLabel = "Video",
        rightIcon = Icons.Rounded.PlayCircle,
        isRightSelected = selectedMode == AppContentMode.VIDEO,
        accentColor = accentColor,
        onSelectLeft = { onSelect(AppContentMode.MUSIC) },
        onSelectRight = { onSelect(AppContentMode.VIDEO) },
        modifier = modifier.height(40.dp).width(196.dp),
    )
}

/**
 * Compact segmented pill inside the Watch / Now Playing sheet for seamless `Audio` <-> `Video` switching.
 */
@Composable
fun StreamModeTogglePill(
    selectedMode: PlaybackMediaMode,
    accentColor: Color,
    onSelect: (PlaybackMediaMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    GlassSegmentedPill(
        leftLabel = "Audio",
        leftIcon = Icons.Rounded.Headphones,
        rightLabel = "Video",
        rightIcon = Icons.Rounded.PlayCircle,
        isRightSelected = selectedMode == PlaybackMediaMode.VIDEO,
        accentColor = accentColor,
        onSelectLeft = { onSelect(PlaybackMediaMode.AUDIO) },
        onSelectRight = { onSelect(PlaybackMediaMode.VIDEO) },
        modifier = modifier.height(36.dp).width(168.dp),
    )
}

@Composable
private fun GlassSegmentedPill(
    leftLabel: String,
    leftIcon: ImageVector,
    rightLabel: String,
    rightIcon: ImageVector,
    isRightSelected: Boolean,
    accentColor: Color,
    onSelectLeft: () -> Unit,
    onSelectRight: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val pillShape = RoundedCornerShape(999.dp)
    LiquidGlassCard(
        modifier = modifier,
        shape = pillShape,
        tint = Color(0xFF101521).copy(alpha = 0.72f),
        blurRadiusPx = 22f,
        blurEnabled = true,
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(3.dp),
        ) {
            val halfWidth = maxWidth / 2
            val thumbOffset by animateDpAsState(
                targetValue = if (isRightSelected) halfWidth else 0.dp,
                animationSpec = spring(
                    dampingRatio = 0.74f,
                    stiffness = Spring.StiffnessMediumLow,
                ),
                label = "pill_thumb_offset",
            )

            Box(
                modifier = Modifier
                    .offset(x = thumbOffset)
                    .width(halfWidth)
                    .fillMaxHeight()
                    .clip(pillShape)
                    .background(accentColor.copy(alpha = 0.28f)),
            )

            Row(modifier = Modifier.fillMaxSize()) {
                SegmentItem(
                    label = leftLabel,
                    icon = leftIcon,
                    selected = !isRightSelected,
                    accentColor = accentColor,
                    onClick = onSelectLeft,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
                SegmentItem(
                    label = rightLabel,
                    icon = rightIcon,
                    selected = isRightSelected,
                    accentColor = accentColor,
                    onClick = onSelectRight,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                )
            }
        }
    }
}

@Composable
private fun SegmentItem(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val contentColor by animateColorAsState(
        targetValue = if (selected) accentColor else AetherColors.TextSecondary,
        label = "segment_color_$label",
    )
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick,
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(15.dp),
        )
        Spacer(Modifier.width(5.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge.copy(
                color = contentColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            ),
        )
    }
}
