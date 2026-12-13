package com.sriram.reelremote.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sriram.reelremote.ui.components.BrandHeaderCard
import com.sriram.reelremote.ui.components.GlassInfoRow
import com.sriram.reelremote.ui.components.GlassPanel
import com.sriram.reelremote.ui.components.SectionHeading
import com.sriram.reelremote.ui.theme.ConnectedGreen
import com.sriram.reelremote.ui.theme.CyanAccent
import com.sriram.reelremote.ui.theme.TextPrimary

@Composable
fun AboutScreen(
    compactWidth: Boolean = false,
    modifier: Modifier = Modifier
) {
    val cardPadding = if (compactWidth) 14.dp else 18.dp

    Column(modifier = modifier.fillMaxWidth()) {
        BrandHeaderCard(
            sectionSubtitle = "REEL REMOTE  •  ABOUT",
            compact = compactWidth
        )

        Spacer(modifier = Modifier.height(12.dp))

        GlassPanel(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 20.dp,
            contentPadding = PaddingValues(cardPadding)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "LAZY RAM SOLUTIONS",
                    color = CyanAccent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.2.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Reel Remote Companion",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Cross-device dark-glass remote suite designed by LAZY RAM SOLUTIONS to pair your Android device with the compact Windows floating dock.",
                    style = MaterialTheme.typography.bodyMedium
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
                SectionHeading(text = "BUILD & ARCHITECTURE")
                Spacer(modifier = Modifier.height(12.dp))
                GlassInfoRow(
                    label = "Brand",
                    value = "LAZY RAM SOLUTIONS",
                    valueColor = CyanAccent
                )
                Spacer(modifier = Modifier.height(9.dp))
                GlassInfoRow(
                    label = "Phase",
                    value = "Phase 3 — Wi-Fi & Controls"
                )
                Spacer(modifier = Modifier.height(9.dp))
                GlassInfoRow(
                    label = "Version",
                    value = "0.3.0-phase3"
                )
                Spacer(modifier = Modifier.height(9.dp))
                GlassInfoRow(
                    label = "Package",
                    value = "com.sriram.reelremote"
                )
                Spacer(modifier = Modifier.height(9.dp))
                GlassInfoRow(
                    label = "Wi-Fi & Gestures",
                    value = "WebSocket + Accessibility",
                    valueColor = ConnectedGreen
                )
            }
        }
    }
}
