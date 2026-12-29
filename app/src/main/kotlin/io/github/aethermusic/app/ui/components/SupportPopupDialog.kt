package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors

/**
 * Voluntary Liquid Glass Support AETHER popup shown on first launch after install
 * and once after each successful app update (unless Don't Show Again was selected).
 * Promotes Star on GitHub and Share — zero ads, payments, paywalls, or locked features.
 * Never interrupts active playback.
 */
@Composable
fun SupportPopupDialog(
    isPostUpdate: Boolean,
    installedVersionName: String,
    accentColor: Color,
    onStarOnGitHub: () -> Unit,
    onShareApp: () -> Unit,
    onMaybeLater: () -> Unit,
    onDontShowAgain: () -> Unit,
) {
    val badgeBg by animateColorAsState(
        targetValue = accentColor.copy(alpha = 0.22f),
        label = "support_popup_badge_bg",
    )

    Dialog(
        onDismissRequest = onMaybeLater,
        properties = DialogProperties(dismissOnBackPress = true, dismissOnClickOutside = true),
    ) {
        LiquidGlassCard(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(26.dp),
            tint = Color(0xFF101522).copy(alpha = 0.94f),
            blurEnabled = false,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .background(badgeBg),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(28.dp),
                    )
                }

                Text(
                    text = if (isPostUpdate) "Updated to v$installedVersionName" else "Support AETHER",
                    style = MaterialTheme.typography.titleLarge.copy(
                        color = AetherColors.TextPrimary,
                        fontWeight = FontWeight.Bold,
                    ),
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "Enjoying AETHER? Star the project on GitHub or share it with friends to help independent open-source development grow.",
                    style = MaterialTheme.typography.bodyMedium.copy(color = AetherColors.TextSecondary),
                    textAlign = TextAlign.Center,
                )

                Text(
                    text = "100% free & open source • No ads, paywalls, or locked features",
                    style = MaterialTheme.typography.labelSmall.copy(color = accentColor),
                    textAlign = TextAlign.Center,
                )

                Spacer(Modifier.height(4.dp))

                FilledTonalButton(
                    onClick = onStarOnGitHub,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = accentColor.copy(alpha = 0.28f),
                        contentColor = accentColor,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Star,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Star on GitHub", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = onShareApp,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        tint = AetherColors.TextPrimary,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Share", color = AetherColors.TextPrimary)
                }

                TextButton(
                    onClick = onMaybeLater,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Maybe Later", color = AetherColors.TextSecondary)
                }

                TextButton(
                    onClick = onDontShowAgain,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("Don't Show Again", color = AetherColors.TextMuted)
                }
            }
        }
    }
}
