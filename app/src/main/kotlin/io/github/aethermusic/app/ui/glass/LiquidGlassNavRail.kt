package io.github.aethermusic.app.ui.glass

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.theme.AetherColors

/**
 * Responsive Liquid Glass Navigation Rail for tablets and expanded landscape displays (>= 600dp).
 */
@Composable
fun LiquidGlassNavRail(
    selected: AetherDestination,
    onSelect: (AetherDestination) -> Unit,
    accentColor: Color = AetherColors.AccentGold,
    modifier: Modifier = Modifier,
) {
    LiquidGlassCard(
        modifier = modifier
            .fillMaxHeight()
            .width(84.dp)
            .statusBarsPadding()
            .padding(vertical = 14.dp, horizontal = 8.dp),
        shape = RoundedCornerShape(26.dp),
        tint = Color(0xFF14110B).copy(alpha = 0.72f),
        blurRadiusPx = 22f,
        blurEnabled = true,
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Aether",
                tint = AetherColors.AccentGoldBright,
                modifier = Modifier.size(28.dp),
            )
            Spacer(Modifier.height(10.dp))
            AetherDestination.entries.forEach { dest ->
                val isSelected = dest == selected
                val icon = when (dest) {
                    AetherDestination.HOME -> Icons.Rounded.Home
                    AetherDestination.SEARCH -> Icons.Rounded.Search
                    AetherDestination.LIBRARY -> Icons.Rounded.LibraryMusic
                }
                LiquidGlassCard(
                    shape = RoundedCornerShape(16.dp),
                    tint = if (isSelected) accentColor.copy(alpha = 0.28f) else Color.Transparent,
                    onClick = { onSelect(dest) },
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = dest.label,
                            tint = if (isSelected) AetherColors.AccentGoldBright else AetherColors.TextSecondary,
                            modifier = Modifier.size(22.dp),
                        )
                        Spacer(Modifier.height(3.dp))
                        Text(
                            text = dest.label,
                            style = MaterialTheme.typography.labelSmall.copy(
                                color = if (isSelected) AetherColors.AccentGoldBright else AetherColors.TextSecondary,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            ),
                        )
                    }
                }
            }
        }
    }
}
