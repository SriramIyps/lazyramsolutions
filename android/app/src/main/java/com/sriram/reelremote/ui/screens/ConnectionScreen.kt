package com.sriram.reelremote.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sriram.reelremote.accessibility.AccessibilitySnapshot
import com.sriram.reelremote.network.ConnectionState
import com.sriram.reelremote.network.ConnectionUiState
import com.sriram.reelremote.ui.components.BrandHeaderCard
import com.sriram.reelremote.ui.components.ConnectControlRow
import com.sriram.reelremote.ui.components.GlassInfoRow
import com.sriram.reelremote.ui.components.GlassInputField
import com.sriram.reelremote.ui.components.GlassPanel
import com.sriram.reelremote.ui.components.HangingSpiderEmblem
import com.sriram.reelremote.ui.components.PairingCodeDisplay
import com.sriram.reelremote.ui.components.SectionHeading
import com.sriram.reelremote.ui.components.StatusPill
import com.sriram.reelremote.ui.theme.AmberStandby
import com.sriram.reelremote.ui.theme.ConnectedGreen
import com.sriram.reelremote.ui.theme.CyanAccent
import com.sriram.reelremote.ui.theme.ErrorCoral

@Composable
fun ConnectionScreen(
    connectionState: ConnectionUiState,
    accessibilityState: AccessibilitySnapshot,
    hostInput: String,
    portInput: String,
    pairingCodeInput: String,
    onHostChange: (String) -> Unit,
    onPortChange: (String) -> Unit,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenPairing: () -> Unit,
    reducedMotion: Boolean = false,
    compactWidth: Boolean = false,
    compactHeight: Boolean = false,
    onActionTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val editable = connectionState.state == ConnectionState.DISCONNECTED
    val codeSlots = List(6) { idx ->
        pairingCodeInput.getOrNull(idx)?.toString() ?: "—"
    }
    val cardPadding = if (compactWidth) 14.dp else 18.dp
    val blockGap = if (compactHeight) 10.dp else 12.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HangingSpiderEmblem(
            reducedMotion = reducedMotion,
            compact = compactHeight
        )

        Spacer(modifier = Modifier.height(if (compactHeight) 2.dp else 4.dp))

        BrandHeaderCard(
            sectionSubtitle = "REEL REMOTE  •  WI-FI LINK",
            compact = compactWidth,
            trailing = {
                StatusPill(
                    connectionState = connectionState.state,
                    reducedMotion = reducedMotion
                )
            }
        )

        Spacer(modifier = Modifier.height(blockGap))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                SectionHeading(text = "DESKTOP WI-FI ENDPOINT")
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassInputField(
                        value = hostInput,
                        onValueChange = onHostChange,
                        label = "Desktop IP",
                        placeholder = "192.168.1.24",
                        enabled = editable,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                        modifier = Modifier.weight(1.75f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    GlassInputField(
                        value = portInput,
                        onValueChange = { raw ->
                            onPortChange(raw.filter { it.isDigit() }.take(5))
                        },
                        label = "Port",
                        placeholder = "8765",
                        enabled = editable,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                GlassInfoRow(
                    label = "Session Host",
                    value = when (connectionState.state) {
                        ConnectionState.CONNECTED -> "${connectionState.host}:${connectionState.port}"
                        ConnectionState.CONNECTING -> "Dialing ${connectionState.host}:${connectionState.port}"
                        ConnectionState.DISCONNECTED -> "Not connected"
                    },
                    valueColor = when (connectionState.state) {
                        ConnectionState.CONNECTED -> ConnectedGreen
                        ConnectionState.CONNECTING -> CyanAccent
                        ConnectionState.DISCONNECTED -> AmberStandby
                    }
                )

                if (connectionState.state == ConnectionState.CONNECTED) {
                    Spacer(modifier = Modifier.height(6.dp))
                    GlassInfoRow(
                        label = "Heartbeat RTT",
                        value = connectionState.lastRttMs?.let { "$it ms" } ?: "Measuring...",
                        valueColor = CyanAccent
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(blockGap))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(horizontal = cardPadding, vertical = 14.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeading(text = "6-DIGIT PAIRING CODE")
                    TextButton(
                        onClick = {
                            onActionTap()
                            onOpenPairing()
                        },
                        modifier = Modifier.heightIn(min = 40.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Text(
                            text = if (pairingCodeInput.length == 6) "EDIT CODE →" else "ENTER CODE →",
                            color = CyanAccent,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                PairingCodeDisplay(
                    codeSlots = codeSlots,
                    caption = when (connectionState.state) {
                        ConnectionState.CONNECTED -> "Authenticated with ${connectionState.serverName ?: "LAZY RAM SOLUTIONS"}"
                        ConnectionState.CONNECTING -> "Verifying 6-digit pairing code..."
                        ConnectionState.DISCONNECTED -> "Match the 6-digit code shown on Windows"
                    },
                    compact = compactWidth
                )
            }
        }

        Spacer(modifier = Modifier.height(blockGap))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            val accReady = accessibilityState.isServiceConnected
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeading(text = "ACCESSIBILITY CONTROL")
                    Text(
                        text = if (accReady) "ENABLED" else "REQUIRED",
                        color = if (accReady) ConnectedGreen else AmberStandby,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (accReady) {
                        "Active and scoped strictly to Instagram. Ready for desktop Reel commands."
                    } else {
                        "Needed to perform swipe, tap, and 2× hold gestures inside Instagram when you send commands from Windows."
                    },
                    style = MaterialTheme.typography.bodySmall
                )
                if (!accReady) {
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedButton(
                        onClick = {
                            onActionTap()
                            onOpenAccessibilitySettings()
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                    ) {
                        Text(
                            text = "OPEN ACCESSIBILITY SETTINGS",
                            color = CyanAccent,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.8.sp
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        ConnectControlRow(
            connectionState = connectionState.state,
            reducedMotion = reducedMotion,
            onConnectClick = {
                onActionTap()
                onConnectClick()
            },
            onDisconnectClick = {
                onActionTap()
                onDisconnectClick()
            }
        )

        Spacer(modifier = Modifier.height(10.dp))

        val noticeColor = when {
            connectionState.isError -> ErrorCoral
            connectionState.state == ConnectionState.CONNECTED -> ConnectedGreen
            connectionState.state == ConnectionState.CONNECTING -> CyanAccent
            else -> AmberStandby
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(noticeColor.copy(alpha = 0.12f))
                .border(1.dp, noticeColor.copy(alpha = 0.32f), RoundedCornerShape(12.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = connectionState.statusMessage,
                color = noticeColor,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center
            )
        }
    }
}
