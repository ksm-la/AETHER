package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountCircle
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import io.github.aethermusic.app.notifications.NotificationPreference
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.innertube.model.AudioQuality
import io.github.aethermusic.innertube.model.InnerTubeAuth
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsBottomSheet(
    accountSession: InnerTubeAuth?,
    crossfadeDurationSec: Int,
    skipNonMusicEnabled: Boolean,
    audioQuality: AudioQuality,
    globalNotificationMode: NotificationPreference = NotificationPreference.PERSONALIZED,
    unreadNotificationCount: Int = 0,
    shortsEnabled: Boolean = true,
    personalizationEnabled: Boolean = true,
    intelligenceSubtitle: String = "Offline Qwen2.5-0.5B mixes & autoplay",
    updateSubtitle: String = "Check GitHub Releases for newer versions",
    scrollToSupport: Boolean = false,
    accentColor: Color,
    onDismiss: () -> Unit,
    onOpenSignIn: () -> Unit,
    onSignOut: () -> Unit,
    onSyncSubscriptions: () -> Unit,
    onCrossfadeChange: (Int) -> Unit,
    onSkipNonMusicChange: (Boolean) -> Unit,
    onAudioQualityChange: (AudioQuality) -> Unit,
    onGlobalNotificationModeChange: (NotificationPreference) -> Unit = {},
    onOpenNotifications: () -> Unit = {},
    onOpenIntelligence: () -> Unit = {},
    onOpenAudioStudio: () -> Unit = {},
    onOpenHistory: () -> Unit = {},
    onOpenPrivateDownloads: () -> Unit = {},
    onShortsEnabledChange: (Boolean) -> Unit = {},
    onPersonalizationEnabledChange: (Boolean) -> Unit = {},
    onOpenEqualizer: () -> Unit,
    onExportBackup: () -> Unit,
    onImportBackup: () -> Unit,
    onOpenUpdates: () -> Unit = {},
    onOpenAboutDisclaimer: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()
    var showEnlargedSupportQr by remember { mutableStateOf(false) }
    var supportSectionY by remember { mutableIntStateOf(0) }

    LaunchedEffect(scrollToSupport, supportSectionY) {
        if (scrollToSupport && supportSectionY > 0) {
            scrollState.animateScrollTo(supportSectionY)
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color(0xFF0E121D),
        contentColor = AetherColors.TextPrimary,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Account & Settings", style = MaterialTheme.typography.titleLarge)

            // Account Sign-In / Sync card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = if (accountSession != null) accentColor.copy(alpha = 0.14f) else Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.AccountCircle,
                            contentDescription = null,
                            tint = if (accountSession != null) accentColor else AetherColors.TextSecondary,
                            modifier = Modifier.size(34.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (accountSession != null) {
                                    accountSession.accountName ?: "Connected Account"
                                } else {
                                    "Sign in to your account"
                                },
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = if (accountSession != null) {
                                    "Personalized feeds & remote subscriptions active"
                                } else {
                                    "Sync subscriptions & get personalized recommendations"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    if (accountSession == null) {
                        FilledTonalButton(
                            onClick = onOpenSignIn,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = accentColor.copy(alpha = 0.24f),
                                contentColor = accentColor,
                            ),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Sign In", fontWeight = FontWeight.Bold)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = onSyncSubscriptions,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sync Subs")
                            }
                            FilledTonalButton(
                                onClick = onSignOut,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = AetherColors.Danger.copy(alpha = 0.20f),
                                    contentColor = AetherColors.Danger,
                                ),
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sign Out")
                            }
                        }
                    }
                }
            }

            // Crossfade 0s..10s slider
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text("Crossfade Transitions", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = if (crossfadeDurationSec == 0) "Off" else "${crossfadeDurationSec}s",
                            style = MaterialTheme.typography.labelLarge.copy(color = accentColor),
                        )
                    }
                    Slider(
                        value = crossfadeDurationSec.toFloat(),
                        valueRange = 0f..10f,
                        steps = 9,
                        onValueChange = { onCrossfadeChange(it.roundToInt()) },
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = accentColor,
                            inactiveTrackColor = Color.White.copy(alpha = 0.14f),
                        ),
                    )
                    Text(
                        text = "Smoothly ramps volume between consecutive tracks",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // SponsorBlock music_offtopic skip toggle
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Skip Non-Music Segments", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Auto-skip intros, outros & skits via SponsorBlock",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    Switch(
                        checked = skipNonMusicEnabled,
                        onCheckedChange = onSkipNonMusicChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF06131C),
                            checkedTrackColor = accentColor,
                        ),
                    )
                }
            }

            // Audio quality selector
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Streaming Quality", style = MaterialTheme.typography.titleSmall)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AudioQuality.entries.forEach { quality ->
                            val selected = quality == audioQuality
                            val tint by animateColorAsState(
                                if (selected) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                label = "qual_${quality.name}",
                            )
                            LiquidGlassCard(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                tint = tint,
                                onClick = { onAudioQualityChange(quality) },
                            ) {
                                Text(
                                    text = quality.name.lowercase().replaceFirstChar(Char::uppercase),
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = if (selected) accentColor else AetherColors.TextPrimary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                }
            }

            // Notifications preferences card (All / Personalized / None + centre shortcut)
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.NotificationsActive,
                                contentDescription = null,
                                tint = AetherColors.AccentGold,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Default Release Alerts", style = MaterialTheme.typography.titleSmall)
                        }
                        FilledTonalButton(
                            onClick = onOpenNotifications,
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = AetherColors.AccentGold.copy(alpha = 0.20f),
                                contentColor = AetherColors.AccentGoldBright,
                            ),
                        ) {
                            Text(
                                text = if (unreadNotificationCount > 0) "Inbox ($unreadNotificationCount)" else "Open Inbox",
                                fontWeight = FontWeight.Bold,
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        NotificationPreference.entries.forEach { option ->
                            val selected = option == globalNotificationMode
                            val tint by animateColorAsState(
                                if (selected) AetherColors.AccentGold.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                                label = "notif_${option.name}",
                            )
                            LiquidGlassCard(
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(16.dp),
                                tint = tint,
                                onClick = { onGlobalNotificationModeChange(option) },
                            ) {
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelLarge.copy(
                                        color = if (selected) AetherColors.AccentGoldBright else AetherColors.TextPrimary,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    ),
                                    modifier = Modifier
                                        .align(Alignment.Center)
                                        .padding(vertical = 8.dp),
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Background checks run periodically (~every 3h) to save battery. Delivery is not real-time.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            // AETHER Intelligence (Offline Qwen2.5-0.5B GGUF mixes & autoplay)
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = AetherColors.AccentGold.copy(alpha = 0.14f),
                blurEnabled = false,
                onClick = onOpenIntelligence,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = AetherColors.AccentGoldBright)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AETHER Intelligence", style = MaterialTheme.typography.titleSmall.copy(color = AetherColors.AccentGoldBright))
                        Text(intelligenceSubtitle, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AetherColors.AccentGold)
                }
            }

            // AETHER Audio Studio (Spatial Audio, 10-Band EQ, Lifelike DSP, Pipeline Telemetry & Quality)
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = AetherColors.AccentGold.copy(alpha = 0.16f),
                onClick = onOpenAudioStudio,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Rounded.Equalizer, contentDescription = null, tint = AetherColors.AccentGoldBright)
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("AETHER Audio Studio", style = MaterialTheme.typography.titleSmall.copy(color = AetherColors.AccentGoldBright))
                        Text("Spatial Audio, 10-Band EQ, Lifelike DSP & Pipeline", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null, tint = AetherColors.AccentGold)
                }
            }

            // Quick feature hubs: Private Downloads, History & Sync
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LiquidGlassCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    tint = Color(0xFF141824).copy(alpha = 0.65f),
                    onClick = onOpenPrivateDownloads,
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("Downloads", style = MaterialTheme.typography.titleSmall)
                        Text("App-private", style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.AccentGold))
                    }
                }
                LiquidGlassCard(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    tint = Color(0xFF141824).copy(alpha = 0.65f),
                    onClick = onOpenHistory,
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("History", style = MaterialTheme.typography.titleSmall)
                        Text("Sync & Search", style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.AccentGold))
                    }
                }
            }

            // Enable/Disable Shorts toggle
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show Shorts in Video Mode", style = MaterialTheme.typography.titleSmall)
                        Text("Disable to hide Shorts everywhere in Aether", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = shortsEnabled,
                        onCheckedChange = onShortsEnabledChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1A1407),
                            checkedTrackColor = AetherColors.AccentGold,
                        ),
                    )
                }
            }

            // Personalized Recommendations toggle
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Personalized Shorts", style = MaterialTheme.typography.titleSmall)
                        Text("Use history, subscriptions, likes & preferred languages", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(
                        checked = personalizationEnabled,
                        onCheckedChange = onPersonalizationEnabledChange,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1A1407),
                            checkedTrackColor = AetherColors.AccentGold,
                        ),
                    )
                }
            }

            // Equalizer shortcut
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
                onClick = onOpenEqualizer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Equalizer,
                        contentDescription = null,
                        tint = accentColor,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("5-Band Equalizer & Bass Boost", style = MaterialTheme.typography.titleSmall)
                        Text("Customize presets and bass strength", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            // One-Tap Backup & Restore
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text("Backup & Restore", style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = "Export or import Liked Songs, playlists & settings (aether_backup.json)",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        FilledTonalButton(
                            onClick = onExportBackup,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.FileUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export")
                        }
                        FilledTonalButton(
                            onClick = onImportBackup,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Import")
                        }
                    }
                }
            }

            // Built-in App Updates (GitHub Releases)
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = accentColor.copy(alpha = 0.12f),
                blurEnabled = false,
                onClick = onOpenUpdates,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SystemUpdate,
                        contentDescription = null,
                        tint = accentColor,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Check for Updates", style = MaterialTheme.typography.titleSmall)
                        Text(updateSubtitle, style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = AetherColors.TextSecondary,
                    )
                }
            }

            // Support AETHER section (completely voluntary, unmodified UPI QR)
            Text(
                text = "Support AETHER",
                style = MaterialTheme.typography.titleSmall.copy(color = accentColor),
                modifier = Modifier
                    .padding(top = 4.dp, start = 4.dp)
                    .onGloballyPositioned { coords ->
                        supportSectionY = coords.positionInParent().y.toInt()
                    },
            )

            SupportAetherCard(
                accentColor = accentColor,
                onExpandQr = { showEnlargedSupportQr = true },
            )

            // About & Disclaimer section
            Text(
                text = "About & Disclaimer",
                style = MaterialTheme.typography.titleSmall.copy(color = accentColor),
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
                onClick = onOpenAboutDisclaimer,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Gavel,
                        contentDescription = null,
                        tint = accentColor,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Disclaimer & Open-Source License", style = MaterialTheme.typography.titleSmall)
                        Text("Aether v1.2.4 • Legal notice & GPL-3.0 license", style = MaterialTheme.typography.bodySmall)
                    }
                    Icon(
                        imageVector = Icons.Rounded.ChevronRight,
                        contentDescription = null,
                        tint = AetherColors.TextSecondary,
                    )
                }
            }
        }
    }

    val context = LocalContext.current
    val supportQrResId = remember(context) {
        context.resources.getIdentifier("support_upi_qr", "drawable", context.packageName)
    }

    if (showEnlargedSupportQr && supportQrResId != 0) {
        Dialog(onDismissRequest = { showEnlargedSupportQr = false }) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                tint = Color(0xFF101522).copy(alpha = 0.94f),
                blurEnabled = false,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.LocalCafe,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "Support AETHER",
                            style = MaterialTheme.typography.titleMedium.copy(
                                color = accentColor,
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(18.dp))
                            .background(Color.White)
                            .padding(12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(
                            painter = painterResource(id = supportQrResId),
                            contentDescription = "UPI QR code to voluntarily support AETHER development",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(260.dp),
                        )
                    }
                    Text(
                        text = "Thank you for supporting AETHER and independent development.",
                        style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                        textAlign = TextAlign.Center,
                    )
                    TextButton(onClick = { showEnlargedSupportQr = false }) {
                        Text("Close", color = accentColor, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SupportAetherCard(
    accentColor: Color,
    onExpandQr: () -> Unit,
) {
    val context = LocalContext.current
    val supportQrResId = remember(context) {
        context.resources.getIdentifier("support_upi_qr", "drawable", context.packageName)
    }
    val adaptiveTint by animateColorAsState(
        targetValue = accentColor.copy(alpha = 0.13f),
        label = "support_card_tint",
    )

    LiquidGlassCard(
        modifier = Modifier
            .fillMaxWidth()
            .animateContentSize(
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioLowBouncy,
                    stiffness = Spring.StiffnessMediumLow,
                ),
            ),
        shape = RoundedCornerShape(22.dp),
        tint = adaptiveTint,
        blurEnabled = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.20f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocalCafe,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(21.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Buy Me a Coffee",
                        style = MaterialTheme.typography.titleSmall.copy(
                            color = AetherColors.TextPrimary,
                            fontWeight = FontWeight.Bold,
                        ),
                    )
                    Text(
                        text = "Voluntary UPI support • No minimum",
                        style = MaterialTheme.typography.labelSmall.copy(color = accentColor),
                    )
                }
            }

            Text(
                text = "Enjoying AETHER? You can optionally support its development. Every contribution is appreciated.",
                style = MaterialTheme.typography.bodySmall.copy(color = AetherColors.TextSecondary),
                textAlign = TextAlign.Center,
            )

            if (supportQrResId != 0) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White)
                        .clickable(onClick = onExpandQr)
                        .padding(10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(
                        painter = painterResource(id = supportQrResId),
                        contentDescription = "UPI QR code to voluntarily support AETHER development",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(204.dp),
                    )
                }

                Text(
                    text = "Tap QR to enlarge for easy scanning",
                    style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
                    textAlign = TextAlign.Center,
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color.White.copy(alpha = 0.06f))
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = "Support QR asset is excluded from public source builds. Place your own drawable-nodpi/support_upi_qr.png locally when building a personal release.",
                        style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
                        textAlign = TextAlign.Center,
                    )
                }
            }

            Text(
                text = "Thank you for supporting AETHER and independent development.",
                style = MaterialTheme.typography.bodySmall.copy(
                    color = AetherColors.TextPrimary,
                    fontWeight = FontWeight.Medium,
                ),
                textAlign = TextAlign.Center,
            )

            Text(
                text = "No ads, paywalls, or locked features.",
                style = MaterialTheme.typography.labelSmall.copy(color = AetherColors.TextMuted),
                textAlign = TextAlign.Center,
            )
        }
    }
}
