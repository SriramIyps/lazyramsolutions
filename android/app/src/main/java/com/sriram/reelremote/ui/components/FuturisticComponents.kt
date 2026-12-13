package com.sriram.reelremote.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sriram.reelremote.network.ConnectionState
import com.sriram.reelremote.ui.theme.AmberStandby
import com.sriram.reelremote.ui.theme.ConnectedGreen
import com.sriram.reelremote.ui.theme.CyanAccent
import com.sriram.reelremote.ui.theme.ErrorCoral
import com.sriram.reelremote.ui.theme.GlassBorderBottom
import com.sriram.reelremote.ui.theme.GlassBorderMid
import com.sriram.reelremote.ui.theme.GlassBorderTop
import com.sriram.reelremote.ui.theme.GlassBottom
import com.sriram.reelremote.ui.theme.GlassMid
import com.sriram.reelremote.ui.theme.GlassTop
import com.sriram.reelremote.ui.theme.InstagramEnd
import com.sriram.reelremote.ui.theme.InstagramMid
import com.sriram.reelremote.ui.theme.InstagramStart
import com.sriram.reelremote.ui.theme.KeyGlowBorder
import com.sriram.reelremote.ui.theme.KeyIdleBottom
import com.sriram.reelremote.ui.theme.KeyIdleTop
import com.sriram.reelremote.ui.theme.TextMuted
import com.sriram.reelremote.ui.theme.TextPrimary
import com.sriram.reelremote.ui.theme.TextSecondary

@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 20.dp,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val shape = RoundedCornerShape(cornerRadius)
    Box(
        modifier = modifier
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    colors = listOf(GlassTop, GlassMid, GlassBottom)
                )
            )
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x285EC8FF), Color.Transparent),
                        center = Offset(size.width * 0.5f, 0f),
                        radius = size.width * 0.65f
                    )
                )
                drawLine(
                    color = Color(0x18FFFFFF),
                    start = Offset(24.dp.toPx(), 1.dp.toPx()),
                    end = Offset(size.width - 24.dp.toPx(), 1.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
                val tick = 14.dp.toPx()
                val inset = 22.dp.toPx()
                drawLine(
                    color = Color(0x6673D6FF),
                    start = Offset(inset, 1.5.dp.toPx()),
                    end = Offset(inset + tick, 1.5.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
                drawLine(
                    color = Color(0x6673D6FF),
                    start = Offset(size.width - inset - tick, 1.5.dp.toPx()),
                    end = Offset(size.width - inset, 1.5.dp.toPx()),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    colors = listOf(GlassBorderTop, GlassBorderMid, GlassBorderBottom)
                ),
                shape = shape
            )
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun SectionHeading(
    text: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        modifier = modifier.semantics { heading() }
    )
}

@Composable
fun BrandHeaderCard(
    sectionSubtitle: String,
    trailing: (@Composable () -> Unit)? = null,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    GlassPanel(
        modifier = modifier.fillMaxWidth(),
        cornerRadius = 20.dp,
        contentPadding = PaddingValues(
            horizontal = if (compact) 14.dp else 16.dp,
            vertical = if (compact) 12.dp else 14.dp
        )
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            InstagramBadge(size = if (compact) 32.dp else 36.dp)
            Spacer(modifier = Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .semantics(mergeDescendants = true) { heading() }
            ) {
                Text(
                    text = "LAZY RAM SOLUTIONS",
                    style = MaterialTheme.typography.titleMedium,
                    fontSize = if (compact) 13.5.sp else 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = sectionSubtitle,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (trailing != null) {
                Spacer(modifier = Modifier.width(8.dp))
                trailing()
            }
        }
    }
}

@Composable
fun HangingSpiderEmblem(
    reducedMotion: Boolean = false,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    val bob: Float
    val sway: Float
    if (reducedMotion) {
        bob = 0f
        sway = 0f
    } else {
        val infinite = rememberInfiniteTransition(label = "spider_idle")
        val animatedBob by infinite.animateFloat(
            initialValue = -2.8f,
            targetValue = 2.8f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bob"
        )
        val animatedSway by infinite.animateFloat(
            initialValue = -3f,
            targetValue = 3f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2250, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "sway"
        )
        bob = animatedBob
        sway = animatedSway
    }

    val width = if (compact) 74.dp else 84.dp
    val height = if (compact) 48.dp else 58.dp

    Canvas(
        modifier = modifier
            .size(width = width, height = height)
            .semantics {
                contentDescription = "LAZY RAM SOLUTIONS cyber spider mascot"
            }
    ) {
        val anchorX = size.width * 0.5f
        val spiderX = anchorX + sway
        val spiderY = size.height * 0.62f + bob
        val knotY = spiderY - 11.dp.toPx()

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(Color(0x366ED7FF), Color.Transparent),
                center = Offset(spiderX, spiderY),
                radius = 26.dp.toPx()
            ),
            radius = 26.dp.toPx(),
            center = Offset(spiderX, spiderY)
        )

        val silkPath = Path().apply {
            moveTo(anchorX, 0f)
            quadraticTo(
                anchorX + (spiderX - anchorX) * 0.35f,
                knotY * 0.5f,
                spiderX,
                knotY
            )
        }
        drawPath(
            path = silkPath,
            color = Color(0x4587DAFF),
            style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        )
        drawPath(
            path = silkPath,
            brush = Brush.verticalGradient(
                colors = listOf(Color(0x66B4D7FF), Color(0xE8DCF6FF))
            ),
            style = Stroke(width = 1.35.dp.toPx(), cap = StrokeCap.Round)
        )

        val starR = 3.3.dp.toPx()
        val star = Path().apply {
            moveTo(spiderX, knotY - starR)
            lineTo(spiderX + starR * 0.45f, knotY - starR * 0.45f)
            lineTo(spiderX + starR, knotY)
            lineTo(spiderX + starR * 0.45f, knotY + starR * 0.45f)
            lineTo(spiderX, knotY + starR)
            lineTo(spiderX - starR * 0.45f, knotY + starR * 0.45f)
            lineTo(spiderX - starR, knotY)
            lineTo(spiderX - starR * 0.45f, knotY - starR * 0.45f)
            close()
        }
        drawPath(path = star, color = Color(0xFFAFE8FF))

        rotate(degrees = -sway * 1.3f, pivot = Offset(spiderX, spiderY)) {
            val legColor = Color(0xE6B2D8FF)
            val legOutline = Color(0xAA10182A)
            val legOffsets = listOf(
                Triple(-5f, -4f, -14f to -4.5f),
                Triple(-5.5f, -1f, -16f to 2f),
                Triple(-5f, 2f, -14f to 8.5f),
                Triple(-3.8f, 4.8f, -10.5f to 13f)
            )
            for ((x0, y0, end) in legOffsets) {
                for (sign in listOf(-1f, 1f)) {
                    val legPath = Path().apply {
                        moveTo(spiderX + x0.dp.toPx() * sign, spiderY + y0.dp.toPx())
                        lineTo(
                            spiderX + (x0 - 5.5f).dp.toPx() * sign,
                            spiderY + (y0 - 2.8f + bob * 0.22f).dp.toPx()
                        )
                        lineTo(
                            spiderX + end.first.dp.toPx() * sign,
                            spiderY + (end.second + bob * 0.32f).dp.toPx()
                        )
                    }
                    drawPath(
                        path = legPath,
                        color = legOutline,
                        style = Stroke(width = 2.8.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = legPath,
                        color = legColor,
                        style = Stroke(width = 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
            }

            drawOval(
                brush = Brush.verticalGradient(
                    colors = listOf(Color(0xFF485886), Color(0xFF1A223B)),
                    startY = spiderY - 8.dp.toPx(),
                    endY = spiderY + 7.dp.toPx()
                ),
                topLeft = Offset(spiderX - 6.dp.toPx(), spiderY - 8.dp.toPx()),
                size = Size(12.dp.toPx(), 11.dp.toPx())
            )
            drawOval(
                color = Color(0xA691D0FF),
                topLeft = Offset(spiderX - 6.dp.toPx(), spiderY - 8.dp.toPx()),
                size = Size(12.dp.toPx(), 11.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )
            drawOval(
                color = Color(0xFF1D2642),
                topLeft = Offset(spiderX - 4.3.dp.toPx(), spiderY + 1.dp.toPx()),
                size = Size(8.6.dp.toPx(), 7.2.dp.toPx())
            )
            drawOval(
                color = Color(0xA691D0FF),
                topLeft = Offset(spiderX - 4.3.dp.toPx(), spiderY + 1.dp.toPx()),
                size = Size(8.6.dp.toPx(), 7.2.dp.toPx()),
                style = Stroke(width = 1.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF82ECFF),
                radius = 1.3.dp.toPx(),
                center = Offset(spiderX - 1.9.dp.toPx(), spiderY + 5.6.dp.toPx())
            )
            drawCircle(
                color = Color(0xFF82ECFF),
                radius = 1.3.dp.toPx(),
                center = Offset(spiderX + 1.9.dp.toPx(), spiderY + 5.6.dp.toPx())
            )
        }
    }
}

@Composable
fun InstagramBadge(
    size: Dp = 36.dp,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(10.dp))
            .background(
                Brush.linearGradient(
                    colors = listOf(InstagramStart, InstagramMid, InstagramEnd),
                    start = Offset(0f, 100f),
                    end = Offset(100f, 0f)
                )
            )
            .border(1.dp, Color(0x45FFFFFF), RoundedCornerShape(10.dp))
            .semantics { contentDescription = "Reel Remote emblem" },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(size * 0.54f)) {
            val stroke = 1.7.dp.toPx()
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(2.dp.toPx(), 2.dp.toPx()),
                size = Size(this.size.width - 4.dp.toPx(), this.size.height - 4.dp.toPx()),
                cornerRadius = CornerRadius(4.2.dp.toPx(), 4.2.dp.toPx()),
                style = Stroke(width = stroke)
            )
            drawCircle(
                color = Color.White,
                radius = 4.dp.toPx(),
                style = Stroke(width = stroke)
            )
            drawCircle(
                color = Color.White,
                radius = 1.15.dp.toPx(),
                center = Offset(this.size.width - 5.dp.toPx(), 5.dp.toPx())
            )
        }
    }
}

@Composable
fun StatusPill(
    connectionState: ConnectionState,
    reducedMotion: Boolean = false,
    modifier: Modifier = Modifier
) {
    val statusLabel = when (connectionState) {
        ConnectionState.DISCONNECTED -> "DISCONNECTED"
        ConnectionState.CONNECTING -> "CONNECTING"
        ConnectionState.CONNECTED -> "CONNECTED"
    }
    val statusColor = when (connectionState) {
        ConnectionState.DISCONNECTED -> AmberStandby
        ConnectionState.CONNECTING -> CyanAccent
        ConnectionState.CONNECTED -> ConnectedGreen
    }

    val pulse: Float
    if (reducedMotion) {
        pulse = 0.75f
    } else {
        val infinite = rememberInfiniteTransition(label = "status_pulse")
        val animatedPulse by infinite.animateFloat(
            initialValue = 0.45f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(
                    durationMillis = if (connectionState == ConnectionState.CONNECTING) 650 else 1200,
                    easing = FastOutSlowInEasing
                ),
                repeatMode = RepeatMode.Reverse
            ),
            label = "pulse"
        )
        pulse = animatedPulse
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(statusColor.copy(alpha = 0.15f))
            .border(1.dp, statusColor.copy(alpha = 0.38f), RoundedCornerShape(999.dp))
            .padding(horizontal = 10.dp, vertical = 5.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = "Connection status: $statusLabel"
            },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Canvas(modifier = Modifier.size(10.dp)) {
            drawCircle(
                color = statusColor.copy(alpha = 0.34f * pulse),
                radius = 5.dp.toPx()
            )
            drawCircle(
                color = statusColor.copy(alpha = 0.75f + 0.25f * pulse),
                radius = 2.8.dp.toPx()
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = statusLabel,
            color = statusColor,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.85.sp,
            maxLines = 1
        )
    }
}

@Composable
fun GlassInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        enabled = enabled,
        singleLine = true,
        label = {
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.7.sp
            )
        },
        placeholder = {
            Text(
                text = placeholder,
                color = TextMuted,
                fontSize = 13.sp
            )
        },
        textStyle = TextStyle(
            color = TextPrimary,
            fontFamily = FontFamily.Monospace,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold
        ),
        keyboardOptions = keyboardOptions,
        shape = RoundedCornerShape(13.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = CyanAccent,
            unfocusedBorderColor = GlassBorderMid,
            disabledBorderColor = GlassBorderBottom,
            focusedContainerColor = Color(0x9912192A),
            unfocusedContainerColor = Color(0x880E1422),
            disabledContainerColor = Color(0x550C111D),
            focusedLabelColor = CyanAccent,
            unfocusedLabelColor = TextSecondary,
            disabledLabelColor = TextMuted,
            cursorColor = CyanAccent,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            disabledTextColor = TextSecondary
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun PairingCodeDisplay(
    codeSlots: List<String>,
    caption: String,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clearAndSetSemantics {
                    contentDescription = if (codeSlots.all { it == "—" }) {
                        "Pairing code not generated yet, 6 empty slots"
                    } else {
                        "Pairing code ${codeSlots.joinToString(" ")}"
                    }
                },
            horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 7.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            codeSlots.forEachIndexed { index, symbol ->
                if (index == 3) {
                    Text(
                        text = "•",
                        color = TextMuted,
                        fontSize = if (compact) 12.sp else 14.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(if (compact) 44.dp else 50.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xCC1B2438), Color(0xDD111827))
                            )
                        )
                        .border(
                            width = 1.dp,
                            color = Color(0x4573D6FF),
                            shape = RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = symbol,
                        color = if (symbol == "—") TextMuted else CyanAccent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = if (compact) 17.sp else 19.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
fun ConnectControlRow(
    connectionState: ConnectionState,
    reducedMotion: Boolean = false,
    onConnectClick: () -> Unit,
    onDisconnectClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isConnected = connectionState == ConnectionState.CONNECTED
    val isConnecting = connectionState == ConnectionState.CONNECTING
    val canConnect = connectionState == ConnectionState.DISCONNECTED
    val canDisconnect = connectionState != ConnectionState.DISCONNECTED

    val connectInteraction = remember { MutableInteractionSource() }
    val connectPressed by connectInteraction.collectIsPressedAsState()
    val connectScale by animateFloatAsState(
        targetValue = if (connectPressed && canConnect && !reducedMotion) 0.97f else 1f,
        animationSpec = tween(durationMillis = 90),
        label = "connect_scale"
    )

    val connectBorder = when (connectionState) {
        ConnectionState.CONNECTED -> ConnectedGreen
        ConnectionState.CONNECTING -> CyanAccent
        ConnectionState.DISCONNECTED -> KeyGlowBorder
    }

    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Button(
            onClick = onConnectClick,
            enabled = canConnect,
            interactionSource = connectInteraction,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Transparent,
                contentColor = TextPrimary,
                disabledContainerColor = Color.Transparent,
                disabledContentColor = TextPrimary
            ),
            contentPadding = PaddingValues(0.dp),
            modifier = Modifier
                .weight(1.35f)
                .heightIn(min = 48.dp)
                .height(48.dp)
                .graphicsLayer {
                    scaleX = connectScale
                    scaleY = connectScale
                }
                .clip(RoundedCornerShape(14.dp))
                .background(
                    Brush.verticalGradient(
                        colors = listOf(KeyIdleTop, KeyIdleBottom)
                    )
                )
                .border(
                    width = 1.1.dp,
                    color = connectBorder,
                    shape = RoundedCornerShape(14.dp)
                )
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = when {
                        isConnected -> "CONNECTED"
                        isConnecting -> "CONNECTING..."
                        else -> "CONNECT"
                    },
                    color = when {
                        isConnected -> ConnectedGreen
                        isConnecting -> CyanAccent
                        else -> TextPrimary
                    },
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.1.sp
                )
            }
        }

        OutlinedButton(
            onClick = onDisconnectClick,
            enabled = canDisconnect,
            shape = RoundedCornerShape(14.dp),
            border = BorderStroke(
                width = 1.dp,
                color = if (canDisconnect) ErrorCoral.copy(alpha = 0.65f) else Color(0x2A8EA5C4)
            ),
            colors = ButtonDefaults.outlinedButtonColors(
                containerColor = Color(0x33121826),
                contentColor = ErrorCoral,
                disabledContainerColor = Color(0x220E131F),
                disabledContentColor = TextMuted
            ),
            modifier = Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .height(48.dp)
        ) {
            Text(
                text = "DISCONNECT",
                fontSize = 11.5.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.85.sp,
                maxLines = 1
            )
        }
    }
}

@Composable
fun GlassInfoRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = TextSecondary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            color = valueColor,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GlassSettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clip(RoundedCornerShape(12.dp))
            .toggleable(
                value = checked,
                role = Role.Switch,
                onValueChange = onCheckedChange
            )
            .padding(vertical = 8.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedThumbColor = TextPrimary,
                checkedTrackColor = Color(0x993088B8),
                checkedBorderColor = CyanAccent,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Color(0x66192234),
                uncheckedBorderColor = GlassBorderMid
            )
        )
    }
}
