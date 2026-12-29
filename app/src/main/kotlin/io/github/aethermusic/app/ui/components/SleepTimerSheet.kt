package io.github.aethermusic.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.aethermusic.app.ui.glass.LiquidGlassCard
import io.github.aethermusic.app.ui.theme.AetherColors
import io.github.aethermusic.player.SleepTimerOption

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SleepTimerBottomSheet(
    current: SleepTimerOption,
    remainingMs: Long?,
    accentColor: Color,
    onDismiss: () -> Unit,
    onSelect: (SleepTimerOption) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val options = listOf(
        SleepTimerOption.MIN_15 to "15m",
        SleepTimerOption.MIN_30 to "30m",
        SleepTimerOption.MIN_45 to "45m",
        SleepTimerOption.END_OF_TRACK to "End of Track",
        SleepTimerOption.OFF to "Off",
    )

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
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Rounded.Bedtime,
                    contentDescription = null,
                    tint = accentColor,
                )
                Spacer(Modifier.width(10.dp))
                Column {
                    Text("Sleep Timer", style = MaterialTheme.typography.titleLarge)
                    Text(
                        text = remainingMs?.let {
                            "Fading out in ${formatMillis(it)}"
                        } ?: if (current == SleepTimerOption.END_OF_TRACK) {
                            "Will pause after the current track"
                        } else {
                            "Gently fades volume over the final 5 seconds"
                        },
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }

            Spacer(Modifier.height(18.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                options.forEach { (option, pillLabel) ->
                    val selected = option == current
                    val tint by animateColorAsState(
                        if (selected) accentColor.copy(alpha = 0.28f) else Color.White.copy(alpha = 0.08f),
                        label = "sleep_${option.name}",
                    )
                    LiquidGlassCard(
                        shape = RoundedCornerShape(20.dp),
                        tint = tint,
                        onClick = { onSelect(option) },
                    ) {
                        Text(
                            text = pillLabel,
                            style = MaterialTheme.typography.labelLarge.copy(
                                color = if (selected) accentColor else AetherColors.TextPrimary,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            ),
                            modifier = Modifier.padding(horizontal = 18.dp, vertical = 11.dp),
                        )
                    }
                }
            }
        }
    }
}
