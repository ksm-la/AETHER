package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.aethermusic.app.data.db.NotificationItemEntity
import io.github.aethermusic.app.notifications.NotificationPreference
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationCenterSheet(
    notifications: List<NotificationItemEntity>,
    unreadCount: Int,
    isChecking: Boolean,
    hasNotificationPermission: Boolean,
    onRequestPermission: () -> Unit,
    onCheckNow: () -> Unit,
    onMarkRead: (String) -> Unit,
    onMarkAllRead: () -> Unit,
    onClearAll: () -> Unit,
    onOpenItem: (NotificationItemEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gold = AetherColors.AccentGold

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = AetherColors.GoldSurface,
        contentColor = AetherColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
                .padding(bottom = 18.dp),
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Notifications", style = MaterialTheme.typography.titleLarge)
                        if (unreadCount > 0) {
                            Spacer(Modifier.width(8.dp))
                            Box(
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .background(gold)
                                    .padding(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text(
                                    text = "$unreadCount new",
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        color = Color(0xFF1A1407),
                                        fontWeight = FontWeight.ExtraBold,
                                    ),
                                )
                            }
                        }
                    }
                    Text(
                        text = "New videos & music releases",
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    )
                }
                IconButton(
                    onClick = onCheckNow,
                    enabled = !isChecking,
                ) {
                    if (isChecking) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = gold,
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Check for updates",
                            tint = gold,
                        )
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            // Honest delayed-delivery status note
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                tint = Color(0xFF211B0F).copy(alpha = 0.72f),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Schedule,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Checked periodically in the background (~every 3h) to save battery. Delivery may be delayed rather than real-time.",
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    )
                }
            }

            // Android 13+ permission prompt banner when not granted
            if (!hasNotificationPermission) {
                Spacer(Modifier.height(10.dp))
                LiquidGlassCard(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    tint = gold.copy(alpha = 0.14f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = AetherColors.AccentGoldBright,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Allow notifications for alerts when new releases are found.",
                            style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextPrimary),
                            modifier = Modifier.weight(1f),
                        )
                        Spacer(Modifier.width(8.dp))
                        FilledTonalButton(
                            onClick = onRequestPermission,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = gold,
                                contentColor = Color(0xFF1A1407),
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        ) {
                            Text("Allow", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Bulk actions row
            if (notifications.isNotEmpty()) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (unreadCount > 0) {
                        TextButton(onClick = onMarkAllRead) {
                            Icon(
                                imageVector = Icons.Rounded.DoneAll,
                                contentDescription = null,
                                tint = gold,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Mark all read", color = AetherColors.AccentGoldBright)
                        }
                    }
                    TextButton(onClick = onClearAll) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteSweep,
                            contentDescription = null,
                            tint = AetherColors.TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Clear", color = AetherColors.TextSecondary)
                    }
                }
            } else {
                Spacer(Modifier.height(12.dp))
            }

            if (notifications.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 36.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsNone,
                        contentDescription = null,
                        tint = gold.copy(alpha = 0.65f),
                        modifier = Modifier.size(44.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "No updates yet",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Subscribe to channels or follow artists and tap refresh to check for new uploads.",
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(380.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 12.dp),
                ) {
                    items(notifications, key = { it.id }) { item ->
                        NotificationRow(
                            item = item,
                            onClick = { onOpenItem(item) },
                            onMarkRead = { onMarkRead(item.id) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationRow(
    item: NotificationItemEntity,
    onClick: () -> Unit,
    onMarkRead: () -> Unit,
) {
    val gold = AetherColors.AccentGold
    val cardTint = if (item.isRead) {
        Color.White.copy(alpha = 0.04f)
    } else {
        gold.copy(alpha = 0.12f)
    }
    val timeLabel = remember(item.createdAtMs, item.publishedTimeText) {
        item.publishedTimeText?.takeIf { it.isNotBlank() }
            ?: DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(item.createdAtMs))
    }

    LiquidGlassCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        tint = cardTint,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Unread gold indicator dot
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (item.isRead) Color.Transparent else AetherColors.AccentGoldBright),
            )
            Spacer(Modifier.width(8.dp))

            // Thumbnail
            Box(
                modifier = Modifier
                    .width(if (item.isVideo) 86.dp else 54.dp)
                    .aspectRatio(if (item.isVideo) 16f / 9f else 1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color.White.copy(alpha = 0.08f)),
                contentAlignment = Alignment.Center,
            ) {
                if (!item.thumbnailUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = item.thumbnailUrl,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    Icon(
                        imageVector = if (item.isVideo) Icons.Rounded.SmartDisplay else Icons.Rounded.MusicNote,
                        contentDescription = null,
                        tint = gold,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }

            Spacer(Modifier.width(10.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = if (item.isRead) FontWeight.Normal else FontWeight.SemiBold,
                        color = if (item.isRead) AetherColors.TextSecondary else AetherColors.TextPrimary,
                    ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = item.channelName,
                    style = MaterialTheme.typography.labelSmall.copy(color = gold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.08f))
                            .padding(horizontal = 6.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = item.sourceLabel,
                            style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextSecondary),
                        )
                    }
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = timeLabel,
                        style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            if (!item.isRead) {
                IconButton(
                    onClick = onMarkRead,
                    modifier = Modifier.size(32.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Check,
                        contentDescription = "Mark as read",
                        tint = gold,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
    }
}

/**
 * Per-channel / per-artist bell menu offering All, Personalized, and None.
 */
@Composable
fun NotificationBellMenuButton(
    currentMode: NotificationPreference,
    onSelectMode: (NotificationPreference) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val gold = AetherColors.AccentGold
    val iconVec = when (currentMode) {
        NotificationPreference.ALL -> Icons.Rounded.NotificationsActive
        NotificationPreference.PERSONALIZED -> Icons.Rounded.NotificationsNone
        NotificationPreference.NONE -> Icons.Rounded.NotificationsOff
    }
    val tint by animateColorAsState(
        when (currentMode) {
            NotificationPreference.ALL -> AetherColors.AccentGoldBright
            NotificationPreference.PERSONALIZED -> gold
            NotificationPreference.NONE -> AetherColors.TextMuted
        },
        label = "bell_tint",
    )

    Box(modifier = modifier) {
        LiquidGlassCard(
            shape = CircleShape,
            tint = Color.White.copy(alpha = 0.08f),
            onClick = { expanded = true },
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = iconVec,
                    contentDescription = "Notifications: ${currentMode.label}",
                    tint = tint,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = currentMode.label,
                    style = MaterialTheme.typography.labelSmall.copy(color = tint, fontWeight = FontWeight.SemiBold),
                )
            }
        }

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = Color(0xFF1D180F),
        ) {
            NotificationPreference.entries.forEach { option ->
                val optIcon = when (option) {
                    NotificationPreference.ALL -> Icons.Rounded.NotificationsActive
                    NotificationPreference.PERSONALIZED -> Icons.Rounded.NotificationsNone
                    NotificationPreference.NONE -> Icons.Rounded.NotificationsOff
                }
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(
                                text = option.label,
                                color = if (option == currentMode) AetherColors.AccentGoldBright else AetherColors.TextPrimary,
                                fontWeight = if (option == currentMode) FontWeight.Bold else FontWeight.Medium,
                            )
                            Text(
                                text = option.description,
                                style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                            )
                        }
                    },
                    leadingIcon = {
                        Icon(
                            imageVector = optIcon,
                            contentDescription = null,
                            tint = if (option == currentMode) AetherColors.AccentGoldBright else AetherColors.TextSecondary,
                        )
                    },
                    trailingIcon = {
                        if (option == currentMode) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                tint = AetherColors.AccentGoldBright,
                            )
                        }
                    },
                    onClick = {
                        expanded = false
                        onSelectMode(option)
                    },
                )
            }
        }
    }
}

/**
 * Compact header bell icon button with gold unread indicator badge.
 */
@Composable
fun HeaderNotificationBellButton(
    unreadCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.08f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = if (unreadCount > 0) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
            contentDescription = if (unreadCount > 0) "Notifications ($unreadCount unread)" else "Notifications",
            tint = if (unreadCount > 0) AetherColors.AccentGoldBright else AetherColors.TextPrimary,
            modifier = Modifier.size(20.dp),
        )
        if (unreadCount > 0) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 4.dp, end = 4.dp)
                    .clip(CircleShape)
                    .background(AetherColors.AccentGold)
                    .padding(horizontal = 4.dp, vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (unreadCount > 9) "9+" else unreadCount.toString(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        color = Color(0xFF1A1407),
                        fontWeight = FontWeight.ExtraBold,
                    ),
                )
            }
        }
    }
}
