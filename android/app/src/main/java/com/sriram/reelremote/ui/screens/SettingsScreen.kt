package com.sriram.reelremote.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sriram.reelremote.accessibility.AccessibilitySnapshot
import com.sriram.reelremote.network.ConnectionState
import com.sriram.reelremote.network.ConnectionUiState
import com.sriram.reelremote.ui.components.BrandHeaderCard
import com.sriram.reelremote.ui.components.GlassInfoRow
import com.sriram.reelremote.ui.components.GlassPanel
import com.sriram.reelremote.ui.components.GlassSettingToggleRow
import com.sriram.reelremote.ui.components.SectionHeading
import com.sriram.reelremote.ui.theme.AmberStandby
import com.sriram.reelremote.ui.theme.ConnectedGreen
import com.sriram.reelremote.ui.theme.CyanAccent

@Composable
fun SettingsScreen(
    connectionState: ConnectionUiState,
    accessibilityState: AccessibilitySnapshot,
    keepAwake: Boolean,
    onKeepAwakeChange: (Boolean) -> Unit,
    hapticFeedback: Boolean,
    onHapticFeedbackChange: (Boolean) -> Unit,
    reducedMotion: Boolean,
    onReducedMotionChange: (Boolean) -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    compactWidth: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cardPadding = if (compactWidth) 14.dp else 18.dp

    Column(modifier = modifier.fillMaxWidth()) {
        BrandHeaderCard(
            sectionSubtitle = "REEL REMOTE  •  SETTINGS",
            compact = compactWidth
        )

        Spacer(modifier = Modifier.height(12.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionHeading(text = "INTERFACE PREFERENCES")
                Spacer(modifier = Modifier.height(8.dp))

                GlassSettingToggleRow(
                    title = "Keep Screen Awake",
                    subtitle = "Prevent display sleep while LAZY RAM SOLUTIONS companion is open",
                    checked = keepAwake,
                    onCheckedChange = onKeepAwakeChange
                )
                HorizontalDivider(color = Color(0x1E8EA5C4))
                GlassSettingToggleRow(
                    title = "Action Haptics",
                    subtitle = "Subtle tactile confirmation when buttons are tapped",
                    checked = hapticFeedback,
                    onCheckedChange = onHapticFeedbackChange
                )
                HorizontalDivider(color = Color(0x1E8EA5C4))
                GlassSettingToggleRow(
                    title = "Reduced Motion",
                    subtitle = "Minimize ambient mascot and glow animations",
                    checked = reducedMotion,
                    onCheckedChange = onReducedMotionChange
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionHeading(text = "ACCESSIBILITY PERMISSION")
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "LAZY RAM SOLUTIONS uses Android Accessibility exclusively inside Instagram (com.instagram.android) to execute your explicit desktop button commands. It never reads passwords or controls other apps.",
                    style = MaterialTheme.typography.bodySmall
                )
                Spacer(modifier = Modifier.height(12.dp))
                GlassInfoRow(
                    label = "Service Status",
                    value = when {
                        accessibilityState.isServiceConnected -> "Connected & Ready"
                        accessibilityState.isEnabledInSettings -> "Enabled (reconnecting)"
                        else -> "Disabled"
                    },
                    valueColor = if (accessibilityState.isServiceConnected) ConnectedGreen else AmberStandby
                )
                Spacer(modifier = Modifier.height(8.dp))
                GlassInfoRow(
                    label = "Target App Scope",
                    value = if (accessibilityState.inInstagram) "Instagram active" else "Instagram only",
                    valueColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(12.dp))
                OutlinedButton(
                    onClick = onOpenAccessibilitySettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 44.dp)
                ) {
                    Text(
                        text = if (accessibilityState.isServiceConnected) {
                            "MANAGE ACCESSIBILITY SERVICE"
                        } else {
                            "ENABLE ACCESSIBILITY SERVICE"
                        },
                        color = CyanAccent,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.8.sp
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionHeading(text = "CONNECTION DIAGNOSTICS")
                Spacer(modifier = Modifier.height(12.dp))
                GlassInfoRow(
                    label = "WebSocket State",
                    value = connectionState.state.name,
                    valueColor = when (connectionState.state) {
                        ConnectionState.CONNECTED -> ConnectedGreen
                        ConnectionState.CONNECTING -> CyanAccent
                        ConnectionState.DISCONNECTED -> AmberStandby
                    }
                )
                Spacer(modifier = Modifier.height(9.dp))
                GlassInfoRow(
                    label = "Heartbeat RTT",
                    value = connectionState.lastRttMs?.let { "$it ms" } ?: "—",
                    valueColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(9.dp))
                GlassInfoRow(
                    label = "Last Command",
                    value = connectionState.lastCommandFeedback
                )
                Spacer(modifier = Modifier.height(9.dp))
                GlassInfoRow(
                    label = "Settings Storage",
                    value = "Saved locally on device",
                    valueColor = CyanAccent
                )
            }
        }
    }
}
