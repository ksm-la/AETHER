package io.github.aethermusic.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.components.TrackRow
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.app.viewmodel.SearchUiState
import io.github.aethermusic.innertube.model.MediaTrack
import io.github.aethermusic.innertube.model.SearchFilter

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchScreen(
    state: SearchUiState,
    likedIds: Set<String>,
    cachedIds: Set<String>,
    activeTrackId: String?,
    accentColor: Color,
    contentBottomPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String?) -> Unit,
    onClearQuery: () -> Unit,
    onSelectFilter: (SearchFilter) -> Unit,
    onDeleteHistory: (String) -> Unit,
    onClearHistory: () -> Unit,
    onTrackClick: (MediaTrack, List<MediaTrack>) -> Unit,
    onAddToQueue: (MediaTrack) -> Unit,
    onToggleLike: (MediaTrack) -> Unit,
    onAddToPlaylist: (MediaTrack) -> Unit,
    onToggleOffline: (MediaTrack) -> Unit,
    topHeaderPaddingDp: Int = 62,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(top = topHeaderPaddingDp.dp),
    ) {
        Text(
            text = "Search",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 12.dp),
        )

        // Frosted search bar
        LiquidGlassCard(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(54.dp),
            shape = RoundedCornerShape(18.dp),
            tint = Color(0xFF161B2A).copy(alpha = 0.72f),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Rounded.Search,
                    contentDescription = null,
                    tint = AetherColors.TextSecondary,
                    modifier = Modifier.size(21.dp),
                )
                Spacer(Modifier.width(10.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (state.query.isEmpty()) {
                        Text(
                            text = "Songs, albums, artists, playlists...",
                            style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextMuted),
                        )
                    }
                    BasicTextField(
                        value = state.query,
                        onValueChange = onQueryChange,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextPrimary),
                        cursorBrush = SolidColor(accentColor),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onSubmitSearch(null) }),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (state.query.isNotEmpty()) {
                    IconButton(onClick = onClearQuery, modifier = Modifier.size(32.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Clear search",
                            tint = AetherColors.TextSecondary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(12.dp))

        // Filter pills: Songs, Albums, Artists, Playlists
        LazyRow(
            contentPadding = PaddingValues(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(SearchFilter.entries) { filter ->
                val selected = filter == state.filter
                val tint by animateColorAsState(
                    targetValue = if (selected) accentColor.copy(alpha = 0.28f) else Color(0xFF161A26).copy(alpha = 0.56f),
                    label = "filter_tint_${filter.name}",
                )
                val textColor by animateColorAsState(
                    targetValue = if (selected) accentColor else AetherColors.TextSecondary,
                    label = "filter_text_${filter.name}",
                )
                LiquidGlassCard(
                    shape = RoundedCornerShape(20.dp),
                    tint = tint,
                    onClick = { onSelectFilter(filter) },
                ) {
                    Text(
                        text = filter.label,
                        style = MaterialTheme.typography.labelLarge.copy(
                            color = textColor,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        ),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        when {
            state.query.isBlank() -> {
                if (state.history.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "Start typing to explore millions of tracks",
                            style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextMuted),
                        )
                    }
                } else {
                    Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Recent searches",
                                style = MaterialTheme.typography.titleSmall.copy(color = AetherColors.TextSecondary),
                            )
                            TextButton(onClick = onClearHistory) {
                                Text("Clear", color = accentColor)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.history.forEach { entry ->
                                LiquidGlassCard(
                                    shape = RoundedCornerShape(18.dp),
                                    onClick = { onSubmitSearch(entry) },
                                ) {
                                    Row(
                                        modifier = Modifier.padding(start = 12.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.History,
                                            contentDescription = null,
                                            tint = AetherColors.TextSecondary,
                                            modifier = Modifier.size(15.dp),
                                        )
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = entry,
                                            style = MaterialTheme.typography.labelLarge,
                                        )
                                        Spacer(Modifier.width(4.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Remove",
                                            tint = AetherColors.TextMuted,
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { onDeleteHistory(entry) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            state.isLoading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = accentColor, strokeWidth = 2.5.dp)
                }
            }

            state.errorMessage != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LiquidGlassCard(shape = RoundedCornerShape(22.dp)) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text("Search unavailable", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(6.dp))
                            Text(state.errorMessage, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(10.dp))
                            TextButton(onClick = { onSubmitSearch(null) }) {
                                Text("Retry", color = accentColor)
                            }
                        }
                    }
                }
            }

            state.results.isEmpty() -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = "No ${state.filter.label.lowercase()} found for \"${state.query}\"",
                        style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextSecondary),
                    )
                }
            }

            else -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(
                        start = 8.dp,
                        end = 8.dp,
                        bottom = contentBottomPadding.calculateBottomPadding(),
                    ),
                ) {
                    items(state.results, key = { "${it.type}_${it.id}" }) { item ->
                        val playable = item.isPlayable
                        TrackRow(
                            title = item.title,
                            subtitle = listOfNotNull(
                                item.artist.ifBlank { null },
                                item.album?.ifBlank { null },
                            ).joinToString(" • ").ifBlank { item.type.name.lowercase().replaceFirstChar(Char::uppercase) },
                            artworkUrl = item.artworkUrl,
                            durationText = item.durationText,
                            isActive = item.id == activeTrackId,
                            isLiked = item.id in likedIds,
                            isCached = item.id in cachedIds,
                            accentColor = accentColor,
                            onClick = { onTrackClick(item, state.results) },
                            onAddToQueue = if (playable) ({ onAddToQueue(item) }) else null,
                            onToggleLike = if (playable) ({ onToggleLike(item) }) else null,
                            onAddToPlaylist = if (playable) ({ onAddToPlaylist(item) }) else null,
                            onToggleOffline = if (playable) ({ onToggleOffline(item) }) else null,
                        )
                    }
                }
            }
        }
    }
}
