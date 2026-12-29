package io.github.aethermusic.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DownloadForOffline
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.aethermusic.app.BuildConfig
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors

data class DisclaimerClause(
    val title: String,
    val body: String,
)

object LegalDisclaimerContent {
    val clauses: List<DisclaimerClause> = listOf(
        DisclaimerClause(
            title = "No Media Hosting",
            body = "Aether is an independent, client-side audio player. It does not host, upload, store, or distribute any media files, playlists, or copyrighted audio on any server.",
        ),
        DisclaimerClause(
            title = "No Third-Party Affiliation",
            body = "Aether is not affiliated with, endorsed by, sponsored by, or connected to any third-party streaming service or platform. All trademarks, artwork, metadata, and audio remain the property of their respective owners.",
        ),
        DisclaimerClause(
            title = "Authorized Offline Downloads",
            body = "Offline caching and Download to Device features are intended strictly for personal, royalty-free, public-domain, or explicitly authorized content in compliance with applicable copyright laws and service terms.",
        ),
        DisclaimerClause(
            title = "User Responsibility",
            body = "You are solely responsible for how you access, cache, or listen to media through this application and for complying with the laws of your jurisdiction.",
        ),
    )

    val licenseSummary =
        "Aether is free, open-source software released under the GNU General Public License v3.0 (GPL-3.0). " +
            "You are free to use, study, share, and modify this software under the terms of the GPL-3.0 license.\n\n" +
            "This software is distributed in the hope that it will be useful, but WITHOUT ANY WARRANTY; " +
            "without even the implied warranty of MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. " +
            "See the LICENSE and DISCLAIMER.md files in the repository root for complete legal terms."

    val openSourceCredits =
        "Built with open-source components including Kotlin, Jetpack Compose, AndroidX Media3, " +
            "Room, DataStore, Palette, Ktor, Coil, and kotlinx.serialization."
}

enum class DisclaimerContext {
    FIRST_LAUNCH,
    DOWNLOAD_TO_DEVICE,
}

@Composable
fun DisclaimerGlassDialog(
    context: DisclaimerContext,
    accentColor: Color,
    targetTrackTitle: String? = null,
    onAgree: () -> Unit,
    onCancel: (() -> Unit)? = null,
) {
    val isMandatory = onCancel == null
    val title = when (context) {
        DisclaimerContext.FIRST_LAUNCH -> "Legal Disclaimer"
        DisclaimerContext.DOWNLOAD_TO_DEVICE -> "Download to Device Notice"
    }
    val subtitle = when (context) {
        DisclaimerContext.FIRST_LAUNCH -> "Please read and accept before using Aether"
        DisclaimerContext.DOWNLOAD_TO_DEVICE -> "One-time notice before saving audio offline"
    }
    val icon = when (context) {
        DisclaimerContext.FIRST_LAUNCH -> Icons.Rounded.Gavel
        DisclaimerContext.DOWNLOAD_TO_DEVICE -> Icons.Rounded.DownloadForOffline
    }

    Dialog(
        onDismissRequest = { onCancel?.invoke() },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory,
            dismissOnClickOutside = !isMandatory,
            usePlatformDefaultWidth = false,
        ),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                tint = Color(0xFF0E121D).copy(alpha = 0.90f),
                blurRadiusPx = 36f,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(22.dp),
                ) {
                    // Header badge + title
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(accentColor.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = accentColor,
                                modifier = Modifier.size(22.dp),
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleLarge,
                            )
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }

                    if (!targetTrackTitle.isNullOrBlank() && context == DisclaimerContext.DOWNLOAD_TO_DEVICE) {
                        Spacer(Modifier.height(12.dp))
                        LiquidGlassCard(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            tint = accentColor.copy(alpha = 0.12f),
                        ) {
                            Text(
                                text = "Selected track: $targetTrackTitle",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = accentColor,
                                ),
                                maxLines = 2,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Scrollable clauses for clean readability on compact screens
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        LegalDisclaimerContent.clauses.forEach { clause ->
                            LiquidGlassCard(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                tint = Color.White.copy(alpha = 0.05f),
                                blurRadiusPx = 0f,
                            ) {
                                Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                    Text(
                                        text = clause.title,
                                        style = MaterialTheme.typography.titleSmall.copy(
                                            color = AetherColors.TextPrimary,
                                        ),
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    Text(
                                        text = clause.body,
                                        style = MaterialTheme.typography.bodySmall.copy(
                                            color = AetherColors.TextSecondary,
                                        ),
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Button(
                        onClick = onAgree,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = accentColor,
                            contentColor = Color(0xFF06131C),
                        ),
                    ) {
                        Text(
                            text = "I Understand & Agree",
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = Color(0xFF06131C),
                                fontWeight = FontWeight.Bold,
                            ),
                        )
                    }

                    if (onCancel != null) {
                        Spacer(Modifier.height(6.dp))
                        TextButton(
                            onClick = onCancel,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "Cancel",
                                style = MaterialTheme.typography.labelLarge.copy(
                                    color = AetherColors.TextSecondary,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutDisclaimerBottomSheet(
    disclaimerAccepted: Boolean,
    downloadDisclaimerAccepted: Boolean,
    accentColor: Color,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Disclaimer & Open-Source License",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f),
                )
                IconButton(onClick = onDismiss) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = AetherColors.TextSecondary,
                    )
                }
            }

            // App identity & version card
            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(accentColor.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.VerifiedUser,
                            contentDescription = null,
                            tint = accentColor,
                            modifier = Modifier.size(22.dp),
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aether",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} • GPL-3.0 • io.github.aethermusic",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }

            // Legal Disclaimer section
            Text(
                text = "Legal Disclaimer",
                style = MaterialTheme.typography.titleSmall.copy(color = accentColor),
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    LegalDisclaimerContent.clauses.forEach { clause ->
                        Column {
                            Text(
                                text = clause.title,
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = clause.body,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            // Consent status pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ConsentStatusChip(
                    label = if (disclaimerAccepted) "Launch notice accepted" else "Launch notice pending",
                    accepted = disclaimerAccepted,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                )
                ConsentStatusChip(
                    label = if (downloadDisclaimerAccepted) "Download notice accepted" else "Download notice pending",
                    accepted = downloadDisclaimerAccepted,
                    accentColor = accentColor,
                    modifier = Modifier.weight(1f),
                )
            }

            // Open-Source License section
            Text(
                text = "Open-Source License",
                style = MaterialTheme.typography.titleSmall.copy(color = accentColor),
                modifier = Modifier.padding(top = 4.dp, start = 4.dp),
            )

            LiquidGlassCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(20.dp),
                tint = Color(0xFF141824).copy(alpha = 0.65f),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "GNU General Public License v3.0 (GPL-3.0)",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    Text(
                        text = LegalDisclaimerContent.licenseSummary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = LegalDisclaimerContent.openSourceCredits,
                        style = MaterialTheme.typography.bodySmall.copy(
                            color = AetherColors.TextMuted,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun ConsentStatusChip(
    label: String,
    accepted: Boolean,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    LiquidGlassCard(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        tint = if (accepted) accentColor.copy(alpha = 0.12f) else Color.White.copy(alpha = 0.05f),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            Icon(
                imageVector = Icons.Rounded.CheckCircle,
                contentDescription = null,
                tint = if (accepted) accentColor else AetherColors.TextMuted,
                modifier = Modifier.size(14.dp),
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(
                    color = if (accepted) accentColor else AetherColors.TextSecondary,
                ),
            )
        }
    }
}
