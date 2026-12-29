package io.github.aethermusic.app.ui.screens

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.components.ArtworkBox
import io.github.aethermusic.app.ui.components.HeaderNotificationBellButton
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.HomeUiState
import io.github.aethermusic.innertube.model.HomeShelf
import io.github.aethermusic.innertube.model.MediaTrack

@Composable
fun HomeScreen(
    state: HomeUiState,
    accentColor: Color,
    contentBottomPadding: PaddingValues,
    topHeaderPaddingDp: Int = 62,
    unreadNotificationCount: Int = 0,
    intelligenceStatusLabel: String = "Standard Local",
    onRefresh: () -> Unit,
    onOpenIntelligence: () -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onItemClick: (MediaTrack, List<MediaTrack>) -> Unit,
) {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(
            top = topHeaderPaddingDp.dp,
            bottom = contentBottomPadding.calculateBottomPadding(),
        ),
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                LiquidGlassCard(
                    modifier = Modifier.size(38.dp),
                    shape = RoundedCornerShape(12.dp),
                    tint = accentColor.copy(alpha = 0.22f),
                    blurEnabled = false,
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.GraphicEq,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(21.dp),
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Aether",
                        style = MaterialTheme.typography.headlineMedium,
                    )
                    Text(
                        text = "Discover sound in glass",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                IconButton(onClick = onOpenHistory) {
                    Icon(
                        imageVector = androidx.compose.material.icons.Icons.Rounded.History,
                        contentDescription = "History",
                        tint = AetherColors.TextSecondary,
                    )
                }
                IconButton(onClick = onRefresh) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh shelves",
                        tint = AetherColors.TextSecondary,
                    )
                }
                HeaderNotificationBellButton(
                    unreadCount = unreadNotificationCount,
                    onClick = onOpenNotifications,
                )
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = "Settings",
                        tint = AetherColors.TextSecondary,
                    )
                }
            }
        }

        item {
            LiquidGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 6.dp),
                shape = RoundedCornerShape(18.dp),
                tint = AetherColors.AccentGold.copy(alpha = 0.14f),
                blurEnabled = false,
                onClick = onOpenIntelligence,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = AetherColors.AccentGoldBright,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "AETHER Intelligence",
                            style = MaterialTheme.typography.titleSmall.copy(color = AetherColors.AccentGoldBright),
                        )
                        Text(
                            text = "$intelligenceStatusLabel • Personalized Mixes & Autoplay",
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        text = "Open",
                        style = MaterialTheme.typography.labelLarge.copy(color = AetherColors.AccentGoldBright),
                    )
                }
            }
        }

        when {
            state.isLoading && state.shelves.isEmpty() -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(340.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                            Spacer(Modifier.height(14.dp))
                            Text(
                                text = "Curating Trending & Quick Picks...",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            state.errorMessage != null && state.shelves.isEmpty() -> {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(24.dp),
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                            ) {
                                Text(
                                    text = "Unable to reach catalog",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = state.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Spacer(Modifier.height(16.dp))
                                FilledTonalButton(
                                    onClick = onRefresh,
                                    colors = ButtonDefaults.filledTonalButtonColors(
                                        containerColor = accentColor.copy(alpha = 0.2f),
                                        contentColor = accentColor,
                                    ),
                                ) {
                                    Text("Retry")
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                items(state.shelves, key = { it.id }) { shelf ->
                    ShelfCarouselSection(
                        shelf = shelf,
                        accentColor = accentColor,
                        onItemClick = { clicked -> onItemClick(clicked, shelf.items) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ShelfCarouselSection(
    shelf: HomeShelf,
    accentColor: Color,
    onItemClick: (MediaTrack) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 20.dp)) {
        Text(
            text = shelf.title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(shelf.items, key = { "${shelf.id}_${it.id}" }) { item ->
                LiquidGlassCard(
                    modifier = Modifier.width(156.dp),
                    shape = RoundedCornerShape(20.dp),
                    tint = Color(0xFF141824).copy(alpha = 0.52f),
                    onClick = { onItemClick(item) },
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Box {
                            ArtworkBox(
                                artworkUrl = item.artworkUrl,
                                contentDescription = item.title,
                                size = 136.dp,
                                cornerRadius = 14.dp,
                            )
                            if (item.isPlayable) {
                                LiquidGlassCard(
                                    modifier = Modifier
                                        .align(Alignment.BottomEnd)
                                        .padding(6.dp)
                                        .size(32.dp),
                                    shape = CircleShape,
                                    tint = Color.Black.copy(alpha = 0.56f),
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play",
                                            tint = accentColor,
                                            modifier = Modifier.size(18.dp),
                                        )
                                    }
                                }
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = item.title,
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = item.artist,
                            style = MaterialTheme.typography.bodySmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}
