package com.sriram.reelremote.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sriram.reelremote.accessibility.AccessibilityBridge
import com.sriram.reelremote.data.SettingsStore
import com.sriram.reelremote.network.ReelWebSocketClient
import com.sriram.reelremote.ui.components.GlassPanel
import com.sriram.reelremote.ui.components.HangingSpiderEmblem
import com.sriram.reelremote.ui.components.InstagramBadge
import com.sriram.reelremote.ui.screens.AboutScreen
import com.sriram.reelremote.ui.screens.ConnectionScreen
import com.sriram.reelremote.ui.screens.PairingScreen
import com.sriram.reelremote.ui.screens.SettingsScreen
import com.sriram.reelremote.ui.theme.CyanAccent
import com.sriram.reelremote.ui.theme.DeepSpaceBg
import com.sriram.reelremote.ui.theme.ReelRemoteTheme
import com.sriram.reelremote.ui.theme.TextPrimary
import com.sriram.reelremote.ui.theme.TextSecondary
import com.sriram.reelremote.ui.theme.VoidBg
import kotlinx.coroutines.delay

enum class RemoteTab(val label: String) {
    CONNECTION("Connect"),
    PAIRING("Pairing"),
    SETTINGS("Settings"),
    ABOUT("About")
}

@Composable
fun ReelRemoteScreen() {
    val context = LocalContext.current
    val settingsStore = remember(context) { SettingsStore(context) }
    val initialPrefs = remember(settingsStore) { settingsStore.load() }

    var selectedTab by rememberSaveable { mutableStateOf(RemoteTab.CONNECTION) }
    var keepAwake by rememberSaveable { mutableStateOf(initialPrefs.keepAwake) }
    var hapticFeedback by rememberSaveable { mutableStateOf(initialPrefs.hapticFeedback) }
    var reducedMotion by rememberSaveable { mutableStateOf(initialPrefs.reducedMotion) }
    var hostInput by rememberSaveable { mutableStateOf(initialPrefs.lastHost) }
    var portInput by rememberSaveable { mutableStateOf(initialPrefs.lastPort) }
    var pairingCodeInput by rememberSaveable { mutableStateOf("") }
    var showSplashIntro by rememberSaveable { mutableStateOf(true) }

    val accessibilityState by AccessibilityBridge.state.collectAsState()

    val wsClient = remember {
        ReelWebSocketClient(
            statusProvider = {
                val acc = AccessibilityBridge.state.value
                acc.isServiceConnected to acc.inInstagram
            },
            commandExecutor = { action, onOutcome ->
                AccessibilityBridge.executeCommand(action, onOutcome)
            }
        )
    }
    val connectionUiState by wsClient.uiState.collectAsState()

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, context) {
        AccessibilityBridge.refreshPermissionState(context)
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                AccessibilityBridge.refreshPermissionState(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    LaunchedEffect(accessibilityState.isServiceConnected, accessibilityState.inInstagram, connectionUiState.state) {
        wsClient.sendClientStatus(
            accessibilityEnabled = accessibilityState.isServiceConnected,
            inInstagram = accessibilityState.inInstagram
        )
    }

    DisposableEffect(wsClient) {
        onDispose {
            wsClient.shutdown()
        }
    }

    val connectAction: () -> Unit = {
        settingsStore.setLastEndpoint(hostInput, portInput)
        wsClient.connect(hostInput, portInput, pairingCodeInput)
    }
    val disconnectAction: () -> Unit = {
        wsClient.disconnect()
    }

    LaunchedEffect(Unit) {
        if (showSplashIntro) {
            delay(if (reducedMotion) 220L else 780L)
            showSplashIntro = false
        }
    }

    val view = LocalView.current
    DisposableEffect(view, keepAwake) {
        view.keepScreenOn = keepAwake
        onDispose {
            view.keepScreenOn = false
        }
    }

    val triggerHaptic: () -> Unit = {
        if (hapticFeedback) {
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepSpaceBg, VoidBg)
                )
            )
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x2273D6FF), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.12f),
                        radius = size.width * 0.85f
                    )
                )
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x16FD1D1D), Color.Transparent),
                        center = Offset(size.width * 0.15f, size.height * 0.30f),
                        radius = size.width * 0.55f
                    )
                )
            }
            .systemBarsPadding()
    ) {
        val compactWidth = maxWidth < 360.dp
        val compactHeight = maxHeight < 640.dp
        val maxContainerWidth = if (maxWidth >= 600.dp) 520.dp else 460.dp
        val horizontalPadding = when {
            compactWidth -> 12.dp
            maxWidth >= 600.dp -> 28.dp
            else -> 18.dp
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = horizontalPadding, vertical = if (compactHeight) 8.dp else 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .widthIn(max = maxContainerWidth)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                contentAlignment = Alignment.TopCenter
            ) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        if (reducedMotion) {
                            fadeIn(tween(120)) togetherWith fadeOut(tween(120))
                        } else {
                            val forward = targetState.ordinal >= initialState.ordinal
                            (slideInHorizontally(tween(220)) { width ->
                                if (forward) width / 8 else -width / 8
                            } + fadeIn(tween(200))) togetherWith
                                (slideOutHorizontally(tween(180)) { width ->
                                    if (forward) -width / 10 else width / 10
                                } + fadeOut(tween(160)))
                        }
                    },
                    label = "tab_transition"
                ) { tab ->
                    when (tab) {
                        RemoteTab.CONNECTION -> ConnectionScreen(
                            connectionState = connectionUiState,
                            accessibilityState = accessibilityState,
                            hostInput = hostInput,
                            portInput = portInput,
                            pairingCodeInput = pairingCodeInput,
                            onHostChange = { hostInput = it },
                            onPortChange = { portInput = it },
                            onConnectClick = connectAction,
                            onDisconnectClick = disconnectAction,
                            onOpenAccessibilitySettings = {
                                AccessibilityBridge.openAccessibilitySettings(context)
                            },
                            onOpenPairing = { selectedTab = RemoteTab.PAIRING },
                            reducedMotion = reducedMotion,
                            compactWidth = compactWidth,
                            compactHeight = compactHeight,
                            onActionTap = triggerHaptic,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                        RemoteTab.PAIRING -> PairingScreen(
                            connectionState = connectionUiState,
                            pairingCodeInput = pairingCodeInput,
                            onPairingCodeChange = { pairingCodeInput = it },
                            onConnectClick = connectAction,
                            onDisconnectClick = disconnectAction,
                            reducedMotion = reducedMotion,
                            compactWidth = compactWidth,
                            onActionTap = triggerHaptic,
                            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                        )
                        RemoteTab.SETTINGS -> SettingsScreen(
                            connectionState = connectionUiState,
                            accessibilityState = accessibilityState,
                            keepAwake = keepAwake,
                            onKeepAwakeChange = {
                                triggerHaptic()
                                keepAwake = it
                                settingsStore.setKeepAwake(it)
                            },
                            hapticFeedback = hapticFeedback,
                            onHapticFeedbackChange = {
                                hapticFeedback = it
                                settingsStore.setHapticFeedback(it)
                                if (it) view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            },
                            reducedMotion = reducedMotion,
                            onReducedMotionChange = {
                                triggerHaptic()
                                reducedMotion = it
                                settingsStore.setReducedMotion(it)
                            },
                            onOpenAccessibilitySettings = {
                                triggerHaptic()
                                AccessibilityBridge.openAccessibilitySettings(context)
                            },
                            compactWidth = compactWidth,
                            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                        )
                        RemoteTab.ABOUT -> AboutScreen(
                            compactWidth = compactWidth,
                            modifier = Modifier.padding(top = 6.dp, bottom = 12.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            GlassBottomNavBar(
                selectedTab = selectedTab,
                compactWidth = compactWidth,
                onSelect = {
                    triggerHaptic()
                    selectedTab = it
                },
                modifier = Modifier
                    .widthIn(max = maxContainerWidth)
                    .fillMaxWidth()
            )
        }

        AnimatedVisibility(
            visible = showSplashIntro,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(if (reducedMotion) 120 else 320))
        ) {
            BrandedSplashOverlay(reducedMotion = reducedMotion)
        }
    }
}

@Composable
private fun BrandedSplashOverlay(reducedMotion: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(DeepSpaceBg, VoidBg)
                )
            )
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0x2A73D6FF), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.42f),
                        radius = size.width * 0.72f
                    )
                )
            }
            .semantics {
                contentDescription = "LAZY RAM SOLUTIONS Reel Remote splash screen"
            },
        contentAlignment = Alignment.Center
    ) {
        GlassPanel(
            modifier = Modifier
                .padding(horizontal = 28.dp)
                .widthIn(max = 320.dp)
                .fillMaxWidth(),
            cornerRadius = 24.dp,
            contentPadding = PaddingValues(horizontal = 24.dp, vertical = 26.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                HangingSpiderEmblem(reducedMotion = reducedMotion)
                Spacer(modifier = Modifier.height(10.dp))
                InstagramBadge(size = 44.dp)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "LAZY RAM SOLUTIONS",
                    color = TextPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.6.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "REEL REMOTE  •  COMPANION",
                    color = CyanAccent,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.1.sp
                )
                Spacer(modifier = Modifier.height(18.dp))
                LinearProgressIndicator(
                    color = CyanAccent,
                    trackColor = Color(0x3373D6FF),
                    modifier = Modifier
                        .width(120.dp)
                        .height(3.dp)
                        .clip(RoundedCornerShape(999.dp))
                )
            }
        }
    }
}

@Composable
private fun GlassBottomNavBar(
    selectedTab: RemoteTab,
    compactWidth: Boolean,
    onSelect: (RemoteTab) -> Unit,
    modifier: Modifier = Modifier
) {
    GlassPanel(
        modifier = modifier,
        cornerRadius = 18.dp,
        contentPadding = PaddingValues(horizontal = if (compactWidth) 6.dp else 8.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(if (compactWidth) 4.dp else 6.dp)
        ) {
            RemoteTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val fgColor by animateColorAsState(
                    targetValue = if (selected) TextPrimary else TextSecondary,
                    animationSpec = tween(160),
                    label = "nav_fg"
                )
                val accentColor by animateColorAsState(
                    targetValue = if (selected) CyanAccent else TextSecondary,
                    animationSpec = tween(160),
                    label = "nav_accent"
                )
                val bgColor by animateColorAsState(
                    targetValue = if (selected) Color(0x30589AD0) else Color.Transparent,
                    animationSpec = tween(160),
                    label = "nav_bg"
                )
                val borderColor by animateColorAsState(
                    targetValue = if (selected) Color(0x8873D6FF) else Color.Transparent,
                    animationSpec = tween(160),
                    label = "nav_border"
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(bgColor)
                        .border(
                            width = 1.dp,
                            color = borderColor,
                            shape = RoundedCornerShape(12.dp)
                        )
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onSelect(tab) }
                        )
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    NavTabIcon(tab = tab, color = accentColor)
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = tab.label,
                        color = fgColor,
                        fontSize = if (compactWidth) 9.5.sp else 10.5.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        letterSpacing = 0.4.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun NavTabIcon(
    tab: RemoteTab,
    color: Color
) {
    Canvas(modifier = Modifier.size(18.dp)) {
        val stroke = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
        val w = size.width
        val h = size.height

        when (tab) {
            RemoteTab.CONNECTION -> {
                drawCircle(
                    color = color,
                    radius = w * 0.17f,
                    center = Offset(w * 0.5f, h * 0.58f),
                    style = stroke
                )
                drawArc(
                    color = color,
                    startAngle = -140f,
                    sweepAngle = 100f,
                    useCenter = false,
                    topLeft = Offset(w * 0.18f, h * 0.14f),
                    size = Size(w * 0.64f, h * 0.64f),
                    style = stroke
                )
            }
            RemoteTab.PAIRING -> {
                val box = w * 0.28f
                val left = w * 0.18f
                val right = w * 0.54f
                val top = h * 0.18f
                val bot = h * 0.54f
                drawRect(color, Offset(left, top), Size(box, box), style = stroke)
                drawRect(color, Offset(right, top), Size(box, box), style = stroke)
                drawRect(color, Offset(left, bot), Size(box, box), style = stroke)
                drawRect(color, Offset(right, bot), Size(box, box), style = stroke)
            }
            RemoteTab.SETTINGS -> {
                drawLine(color, Offset(w * 0.16f, h * 0.34f), Offset(w * 0.84f, h * 0.34f), stroke.width, StrokeCap.Round)
                drawCircle(color, w * 0.11f, Offset(w * 0.38f, h * 0.34f))
                drawLine(color, Offset(w * 0.16f, h * 0.68f), Offset(w * 0.84f, h * 0.68f), stroke.width, StrokeCap.Round)
                drawCircle(color, w * 0.11f, Offset(w * 0.65f, h * 0.68f))
            }
            RemoteTab.ABOUT -> {
                drawCircle(color = color, radius = w * 0.38f, style = stroke)
                drawCircle(color = color, radius = w * 0.06f, center = Offset(w * 0.5f, h * 0.33f))
                drawLine(color, Offset(w * 0.5f, h * 0.46f), Offset(w * 0.5f, h * 0.70f), stroke.width, StrokeCap.Round)
            }
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF070A12)
@Composable
private fun ReelRemoteScreenPreview() {
    ReelRemoteTheme {
        ReelRemoteScreen()
    }
}
