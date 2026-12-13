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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sriram.reelremote.network.ConnectionState
import com.sriram.reelremote.network.ConnectionUiState
import com.sriram.reelremote.ui.components.BrandHeaderCard
import com.sriram.reelremote.ui.components.ConnectControlRow
import com.sriram.reelremote.ui.components.GlassInputField
import com.sriram.reelremote.ui.components.GlassPanel
import com.sriram.reelremote.ui.components.PairingCodeDisplay
import com.sriram.reelremote.ui.components.SectionHeading
import com.sriram.reelremote.ui.components.StatusPill
import com.sriram.reelremote.ui.theme.CyanAccent

@Composable
fun PairingScreen(
    connectionState: ConnectionUiState,
    pairingCodeInput: String,
    onPairingCodeChange: (String) -> Unit,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    reducedMotion: Boolean = false,
    compactWidth: Boolean = false,
    onActionTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val editable = connectionState.state == ConnectionState.DISCONNECTED
    val codeSlots = List(6) { idx ->
        pairingCodeInput.getOrNull(idx)?.toString() ?: "—"
    }
    val cardPadding = if (compactWidth) 14.dp else 18.dp

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        BrandHeaderCard(
            sectionSubtitle = "REEL REMOTE  •  PAIRING",
            compact = compactWidth,
            trailing = {
                StatusPill(
                    connectionState = connectionState.state,
                    reducedMotion = reducedMotion
                )
            }
        )

        Spacer(modifier = Modifier.height(12.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SectionHeading(text = "SESSION PAIRING CODE")
                    Text(
                        text = "6-DIGIT AUTH",
                        color = CyanAccent,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.9.sp
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                PairingCodeDisplay(
                    codeSlots = codeSlots,
                    caption = "Enter the 6-digit code displayed on the LAZY RAM SOLUTIONS Windows dock",
                    compact = compactWidth
                )

                Spacer(modifier = Modifier.height(14.dp))

                GlassInputField(
                    value = pairingCodeInput,
                    onValueChange = { raw ->
                        onPairingCodeChange(raw.filter { it.isDigit() }.take(6))
                    },
                    label = "6-Digit Pairing Code",
                    placeholder = "482910",
                    enabled = editable,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                )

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
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SectionHeading(text = "WI-FI PAIRING SECURITY")

                PairingStepItem(
                    step = "01",
                    title = "Same Local Wi-Fi Network",
                    detail = "Windows binds strictly to your local LAN IP; public internet addresses are blocked."
                )
                PairingStepItem(
                    step = "02",
                    title = "Six-Digit Authentication",
                    detail = "Codes are verified per session and rotate automatically after 5 failed attempts."
                )
                PairingStepItem(
                    step = "03",
                    title = "Automatic Heartbeat & Reconnect",
                    detail = "Unexpected drops trigger backoff reconnection; Reel controls arrive in the next milestone."
                )
            }
        }
    }
}

@Composable
private fun PairingStepItem(
    step: String,
    title: String,
    detail: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(Color(0x2273D6FF))
                .border(1.dp, Color(0x5573D6FF), RoundedCornerShape(9.dp)),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = step,
                color = CyanAccent,
                fontSize = 11.sp,
                fontWeight = FontWeight.ExtraBold
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = detail,
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
